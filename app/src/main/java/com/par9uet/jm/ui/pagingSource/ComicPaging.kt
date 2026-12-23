package com.par9uet.jm.ui.pagingSource

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.par9uet.jm.data.models.Comic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

const val COMIC_DISPLAY_PAGE_SIZE = 40
const val COMIC_REMOTE_PAGE_SIZE = 20

// 滚到距末尾还有这么多项时预取下一批，滑到底前数据已经续上。
private const val COMIC_PREFETCH_DISTANCE = 10

// 数据变动可能让相邻两批出现重复项；跳过这些批次的次数设上限，避免异常接口造成循环。
private const val MAX_DUPLICATE_SKIP_BATCHES = 4

internal fun comicDisplayPagingConfig() = PagingConfig(
    pageSize = COMIC_DISPLAY_PAGE_SIZE,
    initialLoadSize = COMIC_DISPLAY_PAGE_SIZE,
    prefetchDistance = COMIC_PREFETCH_DISTANCE,
    enablePlaceholders = false,
)

/** Remote counts describe the unfiltered result, never Paging's requested loadSize. */
abstract class ComicRemotePagingSource : PagingSource<Int, Comic>() {
    abstract val hasLocalFilters: Boolean
    open val remotePageSize: Int = COMIC_REMOTE_PAGE_SIZE
    var remoteTotalCount: Int? = null
        private set

    protected fun remotePage(
        page: Int,
        data: List<Comic>,
        remoteCount: Int,
        total: Int?,
        hasMore: Boolean? = null,
    ): LoadResult.Page<Int, Comic> {
        val offset = (page.toLong() - 1) * remotePageSize
        val validTotal = total?.takeIf { it >= 0 && it.toLong() >= offset + remoteCount }
        remoteTotalCount = validTotal
        val defaultHasMore = remoteCount >= remotePageSize &&
            (validTotal == null || offset + remoteCount < validTotal)
        return LoadResult.Page(
            data = data,
            prevKey = if (page == 1) null else page - 1,
            nextKey = if (hasMore ?: defaultHasMore) page + 1 else null,
        )
    }

    override fun getRefreshKey(state: PagingState<Int, Comic>): Int? = null
}

internal data class ComicBatch(
    val comics: List<Comic>,
    val totalCount: Int?,
    val hasMore: Boolean,
)

/**
 * 把远端页（每页 12 / 20 / 80 本不等）拼成 40 本的展示批次。
 * 本地过滤必须发生在切片之前，否则后续批次会漏掉被过滤项之前的漫画。
 */
internal class ComicPageSession(
    private val source: ComicRemotePagingSource,
) {
    private data class CachedPage(
        val comics: List<Comic>,
        val nextKey: Int?,
        val total: Int?,
    )

    private val cache = mutableMapOf<Int, CachedPage>()
    private val loadMutex = Mutex()
    private var knownTotal: Int? = null

    private suspend fun fetch(page: Int): CachedPage {
        cache[page]?.let { return it }
        currentCoroutineContext().ensureActive()
        val result = source.load(
            PagingSource.LoadParams.Refresh(
                key = page,
                loadSize = source.remotePageSize,
                placeholdersEnabled = false,
            )
        )
        currentCoroutineContext().ensureActive()
        return when (result) {
            is PagingSource.LoadResult.Error -> throw result.throwable
            is PagingSource.LoadResult.Invalid -> error("漫画列表已失效，请下拉刷新")
            is PagingSource.LoadResult.Page -> CachedPage(
                comics = result.data,
                nextKey = result.nextKey,
                total = source.remoteTotalCount,
            ).also { cache[page] = it }
        }
    }

    suspend fun load(requestedPage: Int): ComicBatch = loadMutex.withLock {
        loadPage(requestedPage.coerceAtLeast(1))
    }

    private suspend fun loadPage(requestedPage: Int): ComicBatch {
        var page = requestedPage
        if (!source.hasLocalFilters) {
            knownTotal?.let { total ->
                page = page.coerceAtMost(((total.toLong() + COMIC_DISPLAY_PAGE_SIZE - 1) / COMIC_DISPLAY_PAGE_SIZE).toInt().coerceAtLeast(1))
            }
        }
        val start = (page - 1) * COMIC_DISPLAY_PAGE_SIZE
        // Local filters must run before slicing, including pages that filter to zero.
        var remotePage: Int? = if (source.hasLocalFilters) 1 else start / source.remotePageSize + 1
        var skipped = if (source.hasLocalFilters) start else start % source.remotePageSize
        val candidates = mutableListOf<Comic>()
        val seenIds = mutableSetOf<Int>()
        var reachedEnd = false
        var visibleTotal = 0
        while (remotePage != null) {
            currentCoroutineContext().ensureActive()
            val result = fetch(remotePage)
            if (!source.hasLocalFilters) knownTotal = result.total ?: knownTotal
            val comics = result.comics.filter { seenIds.add(it.id) }
            if (source.hasLocalFilters) visibleTotal += comics.size
            val toSkip = skipped.coerceAtMost(comics.size)
            skipped -= toSkip
            candidates += comics.drop(toSkip)
            remotePage = result.nextKey
            reachedEnd = remotePage == null
            if (reachedEnd || candidates.size >= COMIC_DISPLAY_PAGE_SIZE) break
        }
        val total = when {
            source.hasLocalFilters -> if (reachedEnd) visibleTotal else null
            knownTotal != null -> knownTotal
            reachedEnd -> start + candidates.size
            else -> null
        }
        // A delete/refresh can invalidate the old last page. Recover without trapping the user.
        if (page > 1 && reachedEnd && candidates.isEmpty()) {
            val lastPage = (((total ?: 0).toLong() + COMIC_DISPLAY_PAGE_SIZE - 1) / COMIC_DISPLAY_PAGE_SIZE).toInt().coerceAtLeast(1)
            if (lastPage < page) return loadPage(lastPage)
        }
        val comics = candidates.take(COMIC_DISPLAY_PAGE_SIZE)
        val hasNext = comics.isNotEmpty() && if (total != null) {
            total.toLong() > start.toLong() + comics.size &&
                (!reachedEnd || candidates.size > COMIC_DISPLAY_PAGE_SIZE)
        } else {
            candidates.size > COMIC_DISPLAY_PAGE_SIZE || !reachedEnd
        }
        return ComicBatch(comics = comics, totalCount = total, hasMore = hasNext)
    }
}

/**
 * 每个刷新 / 筛选条件对应一个 PagingSource：滑到距末尾 [COMIC_PREFETCH_DISTANCE] 项时
 * Paging 会用 nextKey 拉下一批，页面不需要任何“上一页 / 下一页”按钮。
 */
internal class ComicBatchPagingSource(
    source: ComicRemotePagingSource,
) : PagingSource<Int, Comic>() {
    private val session = ComicPageSession(source)
    private val emittedIds = mutableSetOf<Int>()

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Comic> {
        var page = (params.key ?: 1).coerceAtLeast(1)
        return try {
            var attempts = 0
            var batch: ComicBatch
            var fresh: List<Comic>
            while (true) {
                batch = session.load(page)
                fresh = batch.comics.filter { emittedIds.add(it.id) }
                if (fresh.isNotEmpty() || !batch.hasMore || ++attempts >= MAX_DUPLICATE_SKIP_BATCHES) break
                page += 1
            }
            LoadResult.Page(
                data = fresh,
                prevKey = null,
                nextKey = if (batch.hasMore) page + 1 else null,
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            LoadResult.Error(error)
        }
    }

    override fun getRefreshKey(state: PagingState<Int, Comic>): Int? = null
}

/**
 * 漫画列表的统一无缝分页入口：
 * - 筛选条件变化时重建 Pager，从第一批开始重新加载；
 * - 刷新由 Paging 新建 PagingSource（新的会话缓存），不会复用旧页数据。
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun <F : Any> comicPagingFlow(
    filters: Flow<F>,
    sourceFactory: (F) -> ComicRemotePagingSource,
): Flow<PagingData<Comic>> = filters.distinctUntilChanged().flatMapLatest { filter ->
    Pager(
        config = comicDisplayPagingConfig(),
        pagingSourceFactory = { ComicBatchPagingSource(sourceFactory(filter)) },
    ).flow
}
