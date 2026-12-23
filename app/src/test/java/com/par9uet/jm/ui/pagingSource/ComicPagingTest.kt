package com.par9uet.jm.ui.pagingSource

import androidx.paging.PagingSource
import com.par9uet.jm.data.models.Comic
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComicPagingTest {
    @Test
    fun twelveItemWebsitePagesFillFortyItemBatchesWithoutSkipping() = runBlocking {
        val source = FakeSource(134, 12)
        val session = ComicPageSession(source)
        assertEquals((1..40).toList(), session.load(1).comics.map { it.id })
        assertEquals(listOf(1, 2, 3, 4), source.requests)
        assertEquals((41..80).toList(), session.load(2).comics.map { it.id })
        assertEquals((1..7).toList(), source.requests)
        assertEquals((81..120).toList(), session.load(3).comics.map { it.id })
        val last = session.load(4)
        assertEquals((121..134).toList(), last.comics.map { it.id })
        assertFalse(last.hasMore)
    }

    @Test
    fun largeFavoritesOnlyLoadFortyAndRevisitUsesCache() = runBlocking {
        val source = FakeSource(total = 125, pageSize = 20)
        val session = ComicPageSession(source)
        val first = session.load(1)
        assertEquals((1..40).toList(), first.comics.map { it.id })
        assertEquals(listOf(1, 2), source.requests)
        assertEquals(125, first.totalCount)
        assertTrue(first.hasMore)
        assertEquals((41..80).toList(), session.load(2).comics.map { it.id })
        assertEquals(listOf(1, 2, 3, 4), source.requests)
        session.load(1)
        assertEquals(listOf(1, 2, 3, 4), source.requests)
    }

    @Test
    fun eightyItemSearchPageIsSplitWithoutDroppingSecondHalf() = runBlocking {
        val source = FakeSource(total = 165, pageSize = 80)
        val session = ComicPageSession(source)
        assertEquals((1..40).toList(), session.load(1).comics.map { it.id })
        assertEquals((41..80).toList(), session.load(2).comics.map { it.id })
        assertEquals(listOf(1), source.requests)
        assertEquals((81..120).toList(), session.load(3).comics.map { it.id })
        assertEquals((121..160).toList(), session.load(4).comics.map { it.id })
        val last = session.load(5)
        assertEquals((161..165).toList(), last.comics.map { it.id })
        assertFalse(last.hasMore)
        assertEquals(listOf(1, 2, 3), source.requests)
    }

    @Test
    fun listsShorterThanABatchReportNoMore() = runBlocking {
        listOf(0, 1, 20, 40).forEach { total ->
            val batch = ComicPageSession(FakeSource(total, 20)).load(1)
            assertEquals(total, batch.comics.size)
            assertFalse(batch.hasMore)
        }
        val session = ComicPageSession(FakeSource(50, 20))
        val first = session.load(1)
        assertEquals(40, first.comics.size)
        assertTrue(first.hasMore)
        val second = session.load(2)
        assertEquals(10, second.comics.size)
        assertFalse(second.hasMore)
    }

    @Test
    fun unknownHistoryTotalKeepsLoadingBeyondFirstRemotePage() = runBlocking {
        val session = ComicPageSession(FakeSource(65, 20, reportTotal = false))
        val first = session.load(1)
        assertEquals(40, first.comics.size)
        assertTrue(first.hasMore)
        val second = session.load(2)
        assertEquals((41..65).toList(), second.comics.map { it.id })
        assertEquals(65, second.totalCount)
        assertFalse(second.hasMore)
    }

    @Test
    fun filteringRunsBeforePaginationIncludingEmptyRemotePages() = runBlocking {
        val source = FakeSource(240, 20, filter = { it > 40 && it % 2 == 0 })
        val session = ComicPageSession(source)
        val first = session.load(1)
        assertEquals((42..120 step 2).toList(), first.comics.map { it.id })
        assertTrue(first.hasMore)
        val second = session.load(2)
        assertEquals((122..200 step 2).toList(), second.comics.map { it.id })
        assertTrue(second.hasMore)
        val last = session.load(3)
        assertEquals((202..240 step 2).toList(), last.comics.map { it.id })
        assertEquals(100, last.totalCount)
        assertFalse(last.hasMore)
    }

    @Test
    fun smallFilteredListFillsFirstBatchThenStopsWithoutRawTotal() = runBlocking {
        val session = ComicPageSession(FakeSource(160, 80, filter = { it <= 45 }))
        val first = session.load(1)
        assertEquals((1..40).toList(), first.comics.map { it.id })
        assertTrue(first.hasMore)
        val second = session.load(2)
        assertEquals((41..45).toList(), second.comics.map { it.id })
        assertEquals(45, second.totalCount)
        assertFalse(second.hasMore)
    }

    @Test
    fun failedPageCanBeRetriedWithoutReloadingSuccessfulPages() = runBlocking {
        val source = FakeSource(100, 20)
        val session = ComicPageSession(source)
        session.load(1)
        source.failedPage = 4
        var failed = false
        try {
            session.load(2)
        } catch (_: IllegalStateException) {
            failed = true
        }
        assertTrue(failed)
        source.failedPage = null
        assertEquals((41..80).toList(), session.load(2).comics.map { it.id })
        assertEquals(listOf(1, 2, 3, 4, 4), source.requests)
    }

    @Test
    fun shrinkAfterItemsDisappearRecoversWithoutTrappingUser() = runBlocking {
        val source = FakeSource(100, 20, reportTotal = false)
        val session = ComicPageSession(source)
        session.load(1)
        source.total = 45
        val recovered = session.load(3)
        assertEquals((41..45).toList(), recovered.comics.map { it.id })
        assertEquals(45, recovered.totalCount)
        assertFalse(recovered.hasMore)
    }

    @Test
    fun pagingConfigPrefetchesBeforeReachingTheEnd() {
        val config = comicDisplayPagingConfig()
        assertEquals(40, config.pageSize)
        assertEquals(40, config.initialLoadSize)
        assertEquals(10, config.prefetchDistance)
        assertFalse(config.enablePlaceholders)
    }

    @Test
    fun batchSourceReturnsAppendKeysUntilTheLastBatch() = runBlocking {
        val source = ComicBatchPagingSource(FakeSource(125, 20))
        val first = source.load(pageParams(null)) as PagingSource.LoadResult.Page<Int, Comic>
        assertEquals((1..40).toList(), first.data.map { it.id })
        assertNull(first.prevKey)
        assertEquals(2, first.nextKey)
        val second = source.load(pageParams(2)) as PagingSource.LoadResult.Page<Int, Comic>
        assertEquals((41..80).toList(), second.data.map { it.id })
        assertEquals(3, second.nextKey)
        val third = source.load(pageParams(3)) as PagingSource.LoadResult.Page<Int, Comic>
        assertEquals((81..120).toList(), third.data.map { it.id })
        assertEquals(4, third.nextKey)
        val last = source.load(pageParams(4)) as PagingSource.LoadResult.Page<Int, Comic>
        assertEquals((121..125).toList(), last.data.map { it.id })
        assertNull(last.nextKey)
    }

    @Test
    fun batchSourceDropsItemsAlreadyEmittedByEarlierBatches() = runBlocking {
        val source = ComicBatchPagingSource(OverlapSource())
        val first = source.load(pageParams(1)) as PagingSource.LoadResult.Page<Int, Comic>
        val second = source.load(pageParams(2)) as PagingSource.LoadResult.Page<Int, Comic>
        assertEquals((1..40).toList(), first.data.map { it.id })
        assertEquals((41..60).toList(), second.data.map { it.id })
        assertEquals(3, second.nextKey)
        val all = first.data.map { it.id } + second.data.map { it.id }
        assertEquals(all.distinct(), all)
    }

    @Test
    fun batchSourceReportsErrorAndStaysRetryable() = runBlocking {
        val fake = FakeSource(80, 40)
        val source = ComicBatchPagingSource(fake)
        fake.failedPage = 1
        val failure = source.load(pageParams(1))
        assertTrue(failure is PagingSource.LoadResult.Error)
        fake.failedPage = null
        val retry = source.load(pageParams(1)) as PagingSource.LoadResult.Page<Int, Comic>
        assertEquals((1..40).toList(), retry.data.map { it.id })
    }

    @Test
    fun remotePageHasMoreOverrideOnlyAffectsCallersThatPassIt() = runBlocking {
        val defaultPage = OverrideHasMoreSource(
            count = 20,
            total = 100,
            hasMore = null,
        ).load(pageParams(1)) as PagingSource.LoadResult.Page
        assertEquals(2, defaultPage.nextKey)

        val stoppedPage = OverrideHasMoreSource(
            count = 20,
            total = 100,
            hasMore = false,
        ).load(pageParams(1)) as PagingSource.LoadResult.Page
        assertNull(stoppedPage.nextKey)

        val continuedPage = OverrideHasMoreSource(
            count = 5,
            total = 100,
            hasMore = true,
        ).load(pageParams(1)) as PagingSource.LoadResult.Page
        assertEquals(2, continuedPage.nextKey)
    }

    private fun pageParams(key: Int?): PagingSource.LoadParams<Int> =
        PagingSource.LoadParams.Refresh(key = key, loadSize = 40, placeholdersEnabled = false)

    private class OverrideHasMoreSource(
        private val count: Int,
        private val total: Int?,
        private val hasMore: Boolean?,
    ) : ComicRemotePagingSource() {
        override val hasLocalFilters: Boolean get() = false

        override suspend fun load(params: PagingSource.LoadParams<Int>): PagingSource.LoadResult<Int, Comic> {
            val page = params.key ?: 1
            val ids = (1..count).toList()
            return remotePage(
                page = page,
                data = ids.map { Comic.create(it, "Comic $it", emptyList()) },
                remoteCount = count,
                total = total,
                hasMore = hasMore,
            )
        }
    }

    private class FakeSource(
        var total: Int,
        private val pageSize: Int,
        private val reportTotal: Boolean = true,
        private val filter: ((Int) -> Boolean)? = null,
    ) : ComicRemotePagingSource() {
        val requests = mutableListOf<Int>()
        var failedPage: Int? = null
        override val hasLocalFilters: Boolean get() = filter != null
        override val remotePageSize: Int get() = pageSize

        override suspend fun load(params: PagingSource.LoadParams<Int>): PagingSource.LoadResult<Int, Comic> {
            val page = params.key ?: 1
            requests += page
            if (page == failedPage) return PagingSource.LoadResult.Error(IllegalStateException("test network error"))
            val start = (page - 1) * pageSize + 1
            val ids = if (start > total) emptyList() else (start..minOf(start + pageSize - 1, total)).toList()
            return remotePage(
                page = page,
                data = ids.filter { filter?.invoke(it) != false }.map { Comic.create(it, "Comic $it", emptyList()) },
                remoteCount = ids.size,
                total = if (reportTotal) total else null,
            )
        }
    }

    private class OverlapSource : ComicRemotePagingSource() {
        override val hasLocalFilters: Boolean get() = false
        override val remotePageSize: Int get() = 40

        override suspend fun load(params: PagingSource.LoadParams<Int>): PagingSource.LoadResult<Int, Comic> {
            val page = params.key ?: 1
            val start = (page - 1) * 20 + 1
            val ids = if (start > 200) emptyList() else (start..minOf(start + 39, 200)).toList()
            return remotePage(
                page = page,
                data = ids.map { Comic.create(it, "Comic $it", emptyList()) },
                remoteCount = ids.size,
                total = 200,
            )
        }
    }
}
