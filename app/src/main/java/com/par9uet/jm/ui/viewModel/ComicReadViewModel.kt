package com.par9uet.jm.ui.viewModel

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.ImageLoader
import com.par9uet.jm.cache.getComicChapterDownloadDir
import com.par9uet.jm.cache.getComicChapterDownloadPath
import com.par9uet.jm.cache.getDownloadDir
import com.par9uet.jm.cache.getDownloadTreeUri
import com.par9uet.jm.cache.findExistingComicChapterDownloadPath
import com.par9uet.jm.cache.getTreeUriForCachePath
import com.par9uet.jm.cache.setDownloadTreeUri
import com.par9uet.jm.cache.listComicImageFiles
import com.par9uet.jm.cache.isDocumentCachePath
import com.par9uet.jm.cache.listComicImagePaths
import com.par9uet.jm.data.models.Comic
import com.par9uet.jm.data.models.ComicChapter
import com.par9uet.jm.data.models.ComicPicImageState
import com.par9uet.jm.database.model.DownloadComic
import com.par9uet.jm.database.dao.DownloadComicDao
import com.par9uet.jm.repository.ComicRepository
import com.par9uet.jm.retrofit.model.CollectComicResponse
import com.par9uet.jm.retrofit.model.ComicDetailResponse
import com.par9uet.jm.retrofit.model.ComicPicListResponse
import com.par9uet.jm.retrofit.model.NetWorkResult
import com.par9uet.jm.store.LocalSettingManager
import com.par9uet.jm.store.ReadHistoryManager
import com.par9uet.jm.store.ToastManager
import com.par9uet.jm.ui.models.CommonUIState
import com.par9uet.jm.utils.log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream
import kotlin.math.max
import kotlin.math.min

class ComicReadViewModel(
    private val comicRepository: ComicRepository,
    private val picImageLoader: ImageLoader,
    private val localSettingManager: LocalSettingManager,
    private val downloadComicDao: DownloadComicDao,
    private val toastManager: ToastManager,
    private val readHistoryManager: ReadHistoryManager,
) : ViewModel() {
    var isShowToolBar = mutableStateOf(false)
    var currentIndexState = mutableIntStateOf(0)
    var loadedComicId = mutableIntStateOf(-1)
    var readHistoryComicId = mutableIntStateOf(-1)
    var activeChapterId = mutableIntStateOf(-1)
    private val _comicPicState = MutableStateFlow(
        CommonUIState<List<ComicPicImageState>>(
            isLoading = true
        )
    )
    val comicPicState = _comicPicState.asStateFlow()
    private val _comicDetailState = MutableStateFlow(CommonUIState<Comic>())
    val comicDetailState = _comicDetailState.asStateFlow()
    private val _localChapterList = MutableStateFlow<List<ComicChapter>>(emptyList())
    val localChapterList = _localChapterList.asStateFlow()

    val size: Int get() = _comicPicState.value.data?.size ?: 0

    private val _seamChaptersState = MutableStateFlow<Map<Int, List<ComicPicImageState>>>(emptyMap())
    val seamChaptersState = _seamChaptersState.asStateFlow()
    private val seamLoadingChapterIds = mutableSetOf<Int>()
    private val seamFailedChapterIds = mutableSetOf<Int>()
    private var localSession = false
    private val prefetchKeys = mutableSetOf<String>()
    // 内存优化模式下的并发解码信号量，按需创建
    private var decodeSemaphore: Semaphore? = null
    private var decodeSemaphorePermits: Int = 0
    private fun getDecodeSemaphore(): Semaphore? {
        val setting = localSettingManager.localSettingState.value
        if (!setting.readMemoryOptEnabled) return null
        val target = setting.readDecodeConcurrency.coerceAtLeast(1)
        if (decodeSemaphore == null || decodeSemaphorePermits != target) {
            decodeSemaphore = Semaphore(target)
            decodeSemaphorePermits = target
        }
        return decodeSemaphore
    }

    fun getComicDetail(comicId: Int) {
        viewModelScope.launch {
            _comicDetailState.update {
                it.copy(
                    isLoading = true,
                    isError = false,
                    errorMsg = ""
                )
            }
            when (val data = comicRepository.getComicDetail(comicId)) {
                is NetWorkResult.Error -> {
                    _comicDetailState.update {
                        it.copy(
                            isError = true,
                            errorMsg = data.message
                        )
                    }
                }

                is NetWorkResult.Success<ComicDetailResponse> -> {
                    val comic = data.data.toComic()
                    readHistoryComicId.intValue = readHistoryManager.markRead(comic, comicId)
                    _comicDetailState.update {
                        it.copy(
                            data = comic
                        )
                    }
                }
            }
            _comicDetailState.update {
                it.copy(isLoading = false)
            }
        }
    }

    fun clearComicDetail() {
        _comicDetailState.update { CommonUIState() }
    }

    fun collect(comicId: Int) {
        updateCollectState(comicId, true)
    }

    fun unCollect(comicId: Int) {
        updateCollectState(comicId, false)
    }

    private fun updateCollectState(comicId: Int, targetCollect: Boolean) {
        viewModelScope.launch {
            when (val data: NetWorkResult<CollectComicResponse> = if (targetCollect) {
                comicRepository.collectComic(comicId)
            } else {
                comicRepository.unCollectComic(comicId)
            }) {
                is NetWorkResult.Error -> {
                    toastManager.showAsync(data.message)
                }

                is NetWorkResult.Success<CollectComicResponse> -> {
                    toastManager.showAsync(if (targetCollect) "收藏成功" else "取消收藏成功")
                    _comicDetailState.update {
                        it.copy(
                            data = it.data?.copy(isCollect = targetCollect)
                        )
                    }
                }
            }
        }
    }

    fun getComicPicList(comicId: Int, shunt: String, onSuccess: (() -> Unit)? = null) {
        viewModelScope.launch {
            activeChapterId.intValue = comicId
            localSession = false
            _localChapterList.value = emptyList()
            _seamChaptersState.value = emptyMap()
            seamLoadingChapterIds.clear()
            seamFailedChapterIds.clear()
            _comicPicState.update {
                it.copy(
                    isLoading = true,
                    isError = false,
                    errorMsg = ""
                )
            }
            prefetchKeys.clear()
            when (val data = comicRepository.getComicPicList(comicId, shunt)) {
                is NetWorkResult.Error -> {
                    _comicPicState.update {
                        it.copy(
                            isError = true,
                            errorMsg = data.message
                        )
                    }
                }

                is NetWorkResult.Success<ComicPicListResponse> -> {
                    val pages = createRemotePageStates(comicId, data.data)
                    _comicPicState.update {
                        it.copy(data = pages)
                    }
                    registerSeamChapter(comicId, pages)
                    onSuccess?.invoke()
                }
            }
            _comicPicState.update {
                it.copy(
                    isLoading = false
                )
            }
        }
    }

    private fun createRemotePageStates(
        comicId: Int,
        response: ComicPicListResponse,
    ): List<ComicPicImageState> = response.list.mapIndexed { index, item ->
        ComicPicImageState(
            index = index,
            comicId = comicId,
            originSrc = item,
            __scrambleId = response.__scrambleId,
            __speed = response.__speed,
            picImageLoader = picImageLoader,
            imageFetcher = {
                comicRepository.downloadImageBytes(comicId, index)
            }
        )
    }

    /**
     * Start metadata and page-list requests together, but calculate recovery from
     * the persisted chapter key before either response can overwrite reader state.
     */
    fun loadRemoteComicChapter(
        comicId: Int,
        shunt: String,
        restoreReadingMemory: Boolean,
        onSuccess: (savedPageIndex: Int) -> Unit,
    ) {
        activeChapterId.intValue = comicId
        localSession = false
        val historyComicKey = readHistoryManager.historyKeyForChapter(comicId)
        val savedPageIndex = if (restoreReadingMemory) {
            readHistoryManager.lastReadPageIndex(historyComicKey, comicId)
        } else {
            0
        }
        readHistoryComicId.intValue = historyComicKey
        getComicDetail(comicId)
        getComicPicList(comicId, shunt) {
            onSuccess(savedPageIndex)
        }
    }

    fun getLocalComicPicList(
        comicId: Int,
        context: Context,
        restoreReadingMemory: Boolean,
        onSuccess: ((savedPageIndex: Int) -> Unit)? = null,
    ) {
        viewModelScope.launch {
            activeChapterId.intValue = comicId
            localSession = true
            _seamChaptersState.value = emptyMap()
            seamLoadingChapterIds.clear()
            seamFailedChapterIds.clear()
            _comicPicState.update {
                it.copy(
                    isLoading = true,
                    isError = false,
                    errorMsg = ""
                )
            }
            prefetchKeys.clear()
            val downloadComic = downloadComicDao.getById(comicId)
            val groupId = downloadComic?.groupId?.takeIf { it != 0 } ?: comicId
            val savedPageIndex = if (restoreReadingMemory) {
                readHistoryManager.lastReadPageIndex(groupId, comicId)
            } else {
                0
            }
            readHistoryComicId.intValue = groupId
            loadLocalChapterList(comicId, downloadComic)
            if (getDownloadTreeUri(context) == null && downloadComic != null) {
                val inferredTree = downloadComicDao.getByGroupId(groupId)
                    .asSequence()
                    .flatMap { sequenceOf(it.zipPath, it.coverPath) }
                    .mapNotNull(::getTreeUriForCachePath)
                    .firstOrNull()
                if (inferredTree != null) {
                    setDownloadTreeUri(context, inferredTree.toString())
                    localSettingManager.updateDownloadTreeUri(inferredTree.toString())
                }
            }
            val files = resolveLocalChapterFiles(context, comicId, downloadComic)

            if (files.isEmpty()) {
                _comicPicState.update {
                    it.copy(
                        isLoading = false,
                        isError = true,
                        errorMsg = "未找到本地缓存图片"
                    )
                }
                return@launch
            }

            readHistoryManager.markRead(groupId, comicId)
            val pages = files.mapIndexed { index, path ->
                ComicPicImageState(
                    index = index,
                    comicId = comicId,
                    originSrc = path,
                    __scrambleId = Int.MAX_VALUE,
                    __speed = "1",
                    picImageLoader = picImageLoader
                )
            }
            _comicPicState.update {
                it.copy(
                    data = pages,
                    isLoading = false
                )
            }
            registerSeamChapter(comicId, pages)
            onSuccess?.invoke(savedPageIndex)
        }
    }

    private suspend fun resolveLocalChapterFiles(
        context: Context,
        comicId: Int,
        downloadComic: DownloadComic? = null,
    ): List<String> {
        val targetDownloadComic = downloadComic ?: downloadComicDao.getById(comicId)
        val storedPath = targetDownloadComic?.zipPath.orEmpty()
        val customStorageEnabled = getDownloadTreeUri(context) != null
        // Once a custom tree is selected it is the source of truth. Reading
        // the old default path here made multi-page chapters appear to work
        // while still pointing at files that had already been migrated.
        return if (customStorageEnabled && targetDownloadComic != null) {
            runCatching {
                val currentPath = findExistingComicChapterDownloadPath(context, targetDownloadComic)
                    ?: getComicChapterDownloadPath(context, targetDownloadComic)
                listLocalImages(context, currentPath)
            }.getOrDefault(emptyList())
                .ifEmpty {
                    // Do not use a stale default-path URI once a custom tree
                    // is active. The migrated tree is the only source here.
                    emptyList()
                }
        } else {
            storedPath.takeIf(::isDocumentCachePath)?.let { listLocalImages(context, it) }
                ?: ensureLocalImageDir(context, comicId, targetDownloadComic)
                    ?.let(::listComicImageFiles)
                    .orEmpty()
                    .map(File::getAbsolutePath)
        }
    }

    private fun registerSeamChapter(chapterId: Int, pages: List<ComicPicImageState>) {
        if (pages.isEmpty()) return
        _seamChaptersState.update { it + (chapterId to pages) }
    }

    private fun currentChapterOrder(): List<ComicChapter> =
        if (localSession) {
            _localChapterList.value
        } else {
            _comicDetailState.value.data?.comicChapterList.orEmpty()
        }

    private fun isWithinActiveSeamWindow(chapterId: Int): Boolean {
        val active = activeChapterId.intValue
        if (chapterId == active) return true
        val order = currentChapterOrder()
        val activeIndex = order.indexOfFirst { it.id == active }
        val targetIndex = order.indexOfFirst { it.id == chapterId }
        if (activeIndex < 0 || targetIndex < 0) return true
        return kotlin.math.abs(targetIndex - activeIndex) <= 1
    }

    private fun trimSeamWindow(activeId: Int) {
        val order = currentChapterOrder()
        val index = order.indexOfFirst { it.id == activeId }
        if (index < 0) return
        val allowed = HashSet<Int>()
        allowed += activeId
        order.getOrNull(index - 1)?.let { allowed += it.id }
        order.getOrNull(index + 1)?.let { allowed += it.id }
        _seamChaptersState.update { chapters ->
            chapters.filterKeys { it in allowed }
        }
    }

    /**
     * 预加载相邻章节页面但不改动当前阅读章节，也不写入阅读历史；
     * 只有滚动 / 翻页完全进入该章节后才在 [activateSeamChapter] 中记录。
     */
    fun preloadSeamChapter(chapterId: Int, context: Context) {
        if (chapterId <= 0 || chapterId == activeChapterId.intValue) return
        if (_seamChaptersState.value.containsKey(chapterId)) return
        if (chapterId in seamLoadingChapterIds || chapterId in seamFailedChapterIds) return
        seamLoadingChapterIds.add(chapterId)
        viewModelScope.launch {
            val pages: List<ComicPicImageState> = try {
                if (localSession) {
                    val files = resolveLocalChapterFiles(context, chapterId)
                    if (files.isEmpty()) {
                        emptyList()
                    } else {
                        files.mapIndexed { index, path ->
                            ComicPicImageState(
                                index = index,
                                comicId = chapterId,
                                originSrc = path,
                                __scrambleId = Int.MAX_VALUE,
                                __speed = "1",
                                picImageLoader = picImageLoader
                            )
                        }
                    }
                } else {
                    val shunt = localSettingManager.localSettingState.value.shunt
                    when (val data = comicRepository.getComicPicList(chapterId, shunt)) {
                        is NetWorkResult.Error -> {
                            log("预加载章节 " + chapterId + " 失败: " + data.message)
                            emptyList()
                        }

                        is NetWorkResult.Success<ComicPicListResponse> -> {
                            createRemotePageStates(chapterId, data.data)
                        }
                    }
                }
            } catch (e: CancellationException) {
                seamLoadingChapterIds.remove(chapterId)
                throw e
            } catch (e: Exception) {
                log("预加载章节 " + chapterId + " 异常: " + e.message)
                emptyList()
            }
            seamLoadingChapterIds.remove(chapterId)
            if (pages.isEmpty()) {
                seamFailedChapterIds.add(chapterId)
                toastManager.showAsync("章节加载失败")
                return@launch
            }
            if (!isWithinActiveSeamWindow(chapterId)) return@launch
            registerSeamChapter(chapterId, pages)
            val order = currentChapterOrder()
            val activeIndex = order.indexOfFirst { it.id == activeChapterId.intValue }
            val chapterIndex = order.indexOfFirst { it.id == chapterId }
            if (chapterIndex == activeIndex + 1) {
                decodeState(pages.first(), context)
            } else if (chapterIndex == activeIndex - 1) {
                decodeState(pages.last(), context)
            }
        }
    }

    fun maybePreloadSeamNeighbors(
        chapterId: Int,
        pageIndex: Int,
        pageCount: Int,
        context: Context,
    ) {
        if (pageCount <= 0) return
        val chapters = currentChapterOrder()
        val index = chapters.indexOfFirst { it.id == chapterId }
        if (index < 0) return
        if (pageIndex <= SEAM_PRELOAD_EDGE_PAGES) {
            chapters.getOrNull(index - 1)?.let { preloadSeamChapter(it.id, context) }
        }
        if (pageIndex >= pageCount - 1 - SEAM_PRELOAD_EDGE_PAGES) {
            chapters.getOrNull(index + 1)?.let { preloadSeamChapter(it.id, context) }
        }
    }

    fun activateSeamChapter(chapterId: Int, pageIndex: Int, context: Context) {
        if (activeChapterId.intValue == chapterId) return
        val pages = _seamChaptersState.value[chapterId] ?: return
        if (pages.isEmpty()) return
        activeChapterId.intValue = chapterId
        _comicPicState.update {
            it.copy(
                data = pages,
                isLoading = false,
                isError = false,
                errorMsg = ""
            )
        }
        val safeIndex = pageIndex.coerceIn(0, pages.lastIndex)
        val historyKey = readHistoryComicId.intValue.takeIf { it > 0 } ?: chapterId
        if (localSettingManager.localSettingState.value.comicReadingMemoryEnabled) {
            readHistoryManager.saveReadProgress(historyKey, chapterId, safeIndex, pages.size)
        } else {
            readHistoryManager.markRead(historyKey, chapterId)
        }
        trimSeamWindow(chapterId)
        decodeIndex(safeIndex, context)
    }

    fun decodeStates(states: List<ComicPicImageState>, context: Context) {
        for (state in states) {
            decodeState(state, context)
        }
    }

    fun decodeSeamBoundary(chapterId: Int, useFirstPage: Boolean, context: Context) {
        val pages = _seamChaptersState.value[chapterId] ?: return
        val state = if (useFirstPage) pages.firstOrNull() else pages.lastOrNull()
        if (state != null) decodeState(state, context)
    }

    private fun listLocalImages(context: Context, path: String): List<String> {
        if (path.isBlank()) return emptyList()
        return if (isDocumentCachePath(path)) {
            listComicImagePaths(context, path)
        } else {
            listComicImageFiles(File(path)).map(File::getAbsolutePath)
        }
    }

    private suspend fun loadLocalChapterList(comicId: Int, currentComic: DownloadComic?) {
        val groupId = currentComic?.groupId?.takeIf { it != 0 } ?: comicId
        val chapters = downloadComicDao.getCompleteByGroupId(groupId)
        _localChapterList.value = chapters.mapIndexed { index, item ->
            ComicChapter(
                id = item.id,
                name = item.chapterName.ifBlank {
                    if (chapters.size > 1) "第 ${index + 1} 章" else item.name
                }
            )
        }
    }

    private fun ensureLocalImageDir(context: Context, comicId: Int, downloadComic: DownloadComic?): File? {
        val zipPath = downloadComic?.zipPath.orEmpty()
        val directDir = zipPath.takeIf { it.isNotBlank() }?.let(::File)
        if (directDir?.isDirectory == true && listComicImageFiles(directDir).isNotEmpty()) {
            return directDir
        }

        if (downloadComic != null) {
            val namedDir = getComicChapterDownloadDir(context, downloadComic)
            if (namedDir.exists() && listComicImageFiles(namedDir).isNotEmpty()) {
                return namedDir
            }
        }

        val dir = File(getDownloadDir(context), "$comicId")
        if (dir.exists() && dir.listFiles()?.isNotEmpty() == true) {
            return dir
        }
        if (zipPath.isBlank()) {
            return dir.takeIf { it.exists() }
        }
        val zipFile = File(zipPath)
        if (!zipFile.exists()) {
            return dir.takeIf { it.exists() }
        }
        dir.mkdirs()
        ZipInputStream(zipFile.inputStream()).use { zipIn ->
            while (true) {
                val entry = zipIn.nextEntry ?: break
                if (!entry.isDirectory) {
                    val output = File(dir, File(entry.name).name)
                    FileOutputStream(output).use { out ->
                        zipIn.copyTo(out)
                    }
                }
                zipIn.closeEntry()
            }
        }
        return dir
    }

    fun decodeIndex(index: Int, context: Context) {
        if (size <= 0 || index !in 0 until size) return
        log("decode index $index")
        val count = localSettingManager.localSettingState.value.prefetchCount
        val start = max(0, index - count)
        val end = min(size - 1, index + count)
        decode(index, context) {
            for (i in index + 1..end) {
                log("pre decode index $i")
                decode(i, context)
            }
            for (i in index - 1 downTo start) {
                log("pre decode index $i")
                decode(i, context)
            }
        }
    }

    fun decodeVisibleRange(firstIndex: Int, lastIndex: Int, context: Context) {
        if (size <= 0) return
        val count = localSettingManager.localSettingState.value.prefetchCount
        val start = max(0, min(firstIndex, lastIndex) - count)
        val end = min(size - 1, max(firstIndex, lastIndex) + count)
        for (i in start..end) {
            decode(i, context)
        }
    }

    fun prev(context: Context) {
        if (size <= 0) return
        hideToolBar()
        val index = max(0, currentIndexState.intValue - 1)
        currentIndexState.intValue = index
        decodeIndex(index, context)
    }

    fun next(context: Context) {
        if (size <= 0) return
        hideToolBar()
        val index = min(size - 1, currentIndexState.intValue + 1)
        currentIndexState.intValue = index
        decodeIndex(index, context)
    }

    private fun decode(index: Int, context: Context, onComplete: (() -> Unit)? = null) {
        val comicPicImageState = comicPicState.value.data?.getOrNull(index) ?: return
        decodeState(comicPicImageState, context, onComplete)
    }

    private fun decodeState(
        comicPicImageState: ComicPicImageState,
        context: Context,
        onComplete: (() -> Unit)? = null,
    ) {
        val key = comicPicImageState.comicId.toString() + ":" + comicPicImageState.index
        if (prefetchKeys.contains(key)) {
            onComplete?.invoke()
            return
        }
        val setting = localSettingManager.localSettingState.value
        val downscale = setting.readMemoryOptEnabled
        val semaphore = getDecodeSemaphore()
        viewModelScope.launch {
            try {
                if (semaphore != null) {
                    semaphore.withPermit {
                        comicPicImageState.decode(context, downscale = downscale)
                    }
                } else {
                    comicPicImageState.decode(context, downscale = false)
                }
            } catch (e: Exception) {
                log(
                    "decode chapter " + comicPicImageState.comicId +
                        " index " + comicPicImageState.index +
                        " failed: " + e.message
                )
            }
            onComplete?.invoke()
        }
        prefetchKeys.add(key)
    }

    private companion object {
        const val SEAM_PRELOAD_EDGE_PAGES = 2
    }

    fun triggerToolBar() {
        isShowToolBar.value = !isShowToolBar.value
    }

    fun hideToolBar() {
        isShowToolBar.value = false
    }

    fun showToolBar() {
        isShowToolBar.value = true
    }
}
