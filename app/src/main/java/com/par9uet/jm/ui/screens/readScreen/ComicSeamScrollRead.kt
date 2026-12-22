package com.par9uet.jm.ui.screens.readScreen

import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.par9uet.jm.data.models.ComicChapter
import com.par9uet.jm.data.models.ComicPicImageState
import com.par9uet.jm.data.models.ImageResultState
import com.par9uet.jm.store.LocalSettingManager
import com.par9uet.jm.ui.components.ComicPicImage
import com.par9uet.jm.ui.viewModel.ComicReadViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.compose.getKoin
import kotlin.math.max
import kotlin.math.min

/**
 * 有缝 / 无缝衔接的滚动阅读：把当前章节窗口内的已加载章节拼成一个 LazyColumn，
 * 章节间按需插入分割条；滚动进入相邻章节页后才激活该章节并写入阅读历史。
 */
@OptIn(FlowPreview::class)
@Composable
fun ComicSeamScrollRead(
    lazyListState: LazyListState,
    zoomState: ReaderZoomState,
    comicReadViewModel: ComicReadViewModel,
    readableChapters: List<ComicChapter>,
    showDividers: Boolean,
    seekRequest: ReaderSeekRequest?,
    onUpdateSliderValue: (Float) -> Unit,
    onChapterSwitched: (chapterId: Int, pageIndex: Int) -> Unit,
    localSettingManager: LocalSettingManager = getKoin().get(),
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val seamChapters by comicReadViewModel.seamChaptersState.collectAsState()
    val localSetting by localSettingManager.localSettingState.collectAsState()
    val activeChapterId = comicReadViewModel.activeChapterId.intValue

    val orderedChapters = remember(readableChapters, seamChapters) {
        readableChapters.mapIndexedNotNull { index, chapter ->
            seamChapters[chapter.id]?.takeIf { it.isNotEmpty() }?.let { pages ->
                StitchedChapterInfo(
                    chapterId = chapter.id,
                    chapterName = chapter.name.ifBlank { "第 " + (index + 1) + " 章" },
                    pageCount = pages.size,
                )
            }
        }
    }
    val entries = remember(orderedChapters, showDividers) {
        buildStitchedEntries(orderedChapters, showDividers)
    }
    val latestEntries = rememberUpdatedState(entries)
    val latestSeamChapters = rememberUpdatedState(seamChapters)
    val latestOnUpdateSliderValue = rememberUpdatedState(onUpdateSliderValue)
    val latestOnChapterSwitched = rememberUpdatedState(onChapterSwitched)

    LaunchedEffect(readableChapters, activeChapterId) {
        val pageCount = comicReadViewModel.size
        if (pageCount > 0) {
            comicReadViewModel.maybePreloadSeamNeighbors(
                activeChapterId,
                comicReadViewModel.currentIndexState.intValue.coerceIn(0, pageCount - 1),
                pageCount,
                context,
            )
        }
    }

    var handledSeekId by remember { mutableIntStateOf(0) }
    LaunchedEffect(seekRequest?.id, entries) {
        val request = seekRequest ?: return@LaunchedEffect
        if (request.id == handledSeekId) return@LaunchedEffect
        val target = entries.indexOfPage(request.chapterId, request.pageIndex)
        if (target >= 0) {
            handledSeekId = request.id
            lazyListState.scrollToItem(target)
        }
    }

    LaunchedEffect(lazyListState) {
        launch {
            snapshotFlow { lazyListState.isScrollInProgress }
                .filter { it }
                .collect { comicReadViewModel.hideToolBar() }
        }
        launch {
            snapshotFlow {
                lazyListState.layoutInfo.visibleItemsInfo
                    .takeIf { it.isNotEmpty() }
                    ?.let { it.first().index to it.last().index }
            }
                .filterNotNull()
                .distinctUntilChanged()
                .debounce(120)
                .collect { range ->
                    val currentEntries = latestEntries.value
                    val currentChapters = latestSeamChapters.value
                    val count = localSettingManager.localSettingState.value.prefetchCount
                    val start = max(0, range.first - count)
                    val end = min(currentEntries.lastIndex, range.second + count)
                    if (start <= end) {
                        val states = ArrayList<ComicPicImageState>()
                        for (i in start..end) {
                            val page = currentEntries.pageEntryAt(i) ?: continue
                            currentChapters[page.chapterId]?.getOrNull(page.pageIndex)?.let { states += it }
                        }
                        if (states.isNotEmpty()) {
                            comicReadViewModel.decodeStates(states, context)
                        }
                    }
                }
        }
        launch {
            snapshotFlow {
                lazyListState.firstVisibleItemIndex to lazyListState.firstVisibleItemScrollOffset
            }
                .map { it.first }
                .distinctUntilChanged()
                .collect { index ->
                    val page = latestEntries.value.pageEntryAt(index) ?: return@collect
                    val pageCount = latestSeamChapters.value[page.chapterId]?.size ?: 0
                    val activeChapterId = comicReadViewModel.activeChapterId.intValue
                    if (page.chapterId != activeChapterId) {
                        if (pageCount > 0) {
                            comicReadViewModel.activateSeamChapter(page.chapterId, page.pageIndex, context)
                            latestOnChapterSwitched.value(page.chapterId, page.pageIndex)
                        }
                    } else {
                        latestOnUpdateSliderValue.value(page.pageIndex.toFloat())
                        comicReadViewModel.decodeIndex(page.pageIndex, context)
                    }
                    if (pageCount > 0) {
                        comicReadViewModel.maybePreloadSeamNeighbors(
                            page.chapterId,
                            page.pageIndex,
                            pageCount,
                            context,
                        )
                    }
                }
        }
    }

    fun scrollToCurrentPage() {
        val chapterId = comicReadViewModel.activeChapterId.intValue
        val pageIndex = comicReadViewModel.currentIndexState.intValue
        val target = latestEntries.value.indexOfPage(chapterId, pageIndex)
        if (target >= 0) {
            coroutineScope.launch {
                lazyListState.scrollToItem(target)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(localSetting.readTapMode) {
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitFirstDown(
                            requireUnconsumed = true,
                            pass = PointerEventPass.Final
                        )
                        val up = waitForUpOrCancellation(pass = PointerEventPass.Final)
                        if (up != null && !up.isConsumed) {
                            val distance = (up.position - down.position).getDistance()
                            if (distance < 10.dp.toPx()) {
                                val screenHeight = size.height
                                val screenWidth = size.width
                                val clickY = up.position.y
                                val clickX = up.position.x
                                when {
                                    localSetting.readTapMode == "side" && clickX < screenWidth / 3 -> {
                                        comicReadViewModel.prev(context)
                                        scrollToCurrentPage()
                                    }

                                    localSetting.readTapMode == "side" && clickX > screenWidth * 2 / 3 -> {
                                        comicReadViewModel.next(context)
                                        scrollToCurrentPage()
                                    }

                                    localSetting.readTapMode != "side" && clickY < screenHeight / 3 -> {
                                        comicReadViewModel.prev(context)
                                        scrollToCurrentPage()
                                    }

                                    localSetting.readTapMode != "side" && clickY > screenHeight * 2 / 3 -> {
                                        comicReadViewModel.next(context)
                                        scrollToCurrentPage()
                                    }

                                    else -> {
                                        comicReadViewModel.triggerToolBar()
                                    }
                                }
                            }
                        }
                    }
                }
            }
    ) {
        LazyColumn(
            state = lazyListState,
            userScrollEnabled = !zoomState.isZoomed,
            modifier = Modifier
                .fillMaxSize()
                .readerZoomable(zoomState, enableVerticalPan = false) {
                    lazyListState.dispatchRawDelta(it)
                }
        ) {
            itemsIndexed(entries, key = { _, entry -> entry.key }) { _, entry ->
                when (entry) {
                    is StitchedEntry.Page -> {
                        val item = seamChapters[entry.chapterId]?.getOrNull(entry.pageIndex)
                            ?: return@itemsIndexed
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(
                                    when (val state = item.imageResultState) {
                                        is ImageResultState.Success -> state.decodeImageAspectRatio
                                        else -> 9f / 16
                                    }
                                )
                        ) {
                            ComicPicImage(
                                comicPicImageState = item,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    is StitchedEntry.Divider -> ChapterSeamDivider(chapterName = entry.chapterName)
                }
            }
        }
    }
}
