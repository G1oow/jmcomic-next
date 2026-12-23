package com.par9uet.jm.ui.pagingSource

import androidx.paging.PagingSource
import com.par9uet.jm.data.models.Comic
import com.par9uet.jm.data.models.ComicRankCategory
import com.par9uet.jm.data.models.ComicRankPeriod
import com.par9uet.jm.data.models.ComicSearchOrderFilter
import com.par9uet.jm.repository.ComicRepository
import com.par9uet.jm.retrofit.model.CollectComicResponse
import com.par9uet.jm.retrofit.model.ComicDetailResponse
import com.par9uet.jm.retrofit.model.ComicListResponse
import com.par9uet.jm.retrofit.model.ComicPicListResponse
import com.par9uet.jm.retrofit.model.CommentComicResponse
import com.par9uet.jm.retrofit.model.CommentListResponse
import com.par9uet.jm.retrofit.model.HomeSwiperComicListItemResponse
import com.par9uet.jm.retrofit.model.LikeComicResponse
import com.par9uet.jm.retrofit.model.NetWorkResult
import com.par9uet.jm.retrofit.model.WeekRecommendComicResponse
import com.par9uet.jm.retrofit.model.WeekResponse
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekComicPagingSourceTest {
    @Test
    fun requestsServerPagesWithIssueSectionAndClampedPage() {
        val repository = FakeWeekRepository()
        repository.setPage(1, weekPage(25, (1..20).toList()))
        repository.setPage(2, weekPage(25, (21..25).toList()))
        val source = WeekComicPagingSource(
            repository,
            WeekFilter(categoryId = "issue-1", typeId = "manga"),
        )

        val first = loadPage(source, key = -2) as PagingSource.LoadResult.Page
        assertEquals((1..20).toList(), first.data.map { it.id })
        assertEquals(2, first.nextKey)
        assertEquals(listOf(1), repository.requests.map { it.first })
        assertEquals("issue-1", repository.requests[0].second)
        assertEquals("manga", repository.requests[0].third)

        val second = loadPage(source, key = 2) as PagingSource.LoadResult.Page
        assertEquals((21..25).toList(), second.data.map { it.id })
        assertNull(second.nextKey)
        assertEquals(listOf(1, 2), repository.requests.map { it.first })
    }

    @Test
    fun returnsErrorWhenIssueOrSectionIsMissing() {
        val filters = listOf(
            WeekFilter(categoryId = null, typeId = "manga"),
            WeekFilter(categoryId = "issue-1", typeId = null),
            WeekFilter(categoryId = " ", typeId = "manga"),
            WeekFilter(categoryId = "issue-1", typeId = ""),
        )
        filters.forEach { filter ->
            val repository = FakeWeekRepository()
            val result = loadPage(WeekComicPagingSource(repository, filter))
            assertTrue(result is PagingSource.LoadResult.Error)
            assertEquals(
                "请选择期数与分栏",
                (result as PagingSource.LoadResult.Error).throwable.message,
            )
            assertTrue(repository.requests.isEmpty())
        }
    }

    @Test
    fun returnsRequestErrorAndRetriesSamePage() {
        val repository = FakeWeekRepository()
        repository.failure = "周刊接口失败"
        val source = WeekComicPagingSource(
            repository,
            WeekFilter(categoryId = "issue-1", typeId = "manga"),
        )

        val failed = loadPage(source) as PagingSource.LoadResult.Error
        assertEquals("周刊接口失败", failed.throwable.message)

        repository.failure = null
        repository.setPage(1, weekPage(20, (1..20).toList()))
        val retry = loadPage(source) as PagingSource.LoadResult.Page
        assertEquals((1..20).toList(), retry.data.map { it.id })
        assertEquals(listOf(1, 1), repository.requests.map { it.first })
    }

    @Test
    fun stopsOnEmptyPage() {
        val repository = FakeWeekRepository()
        repository.setPage(1, weekPage(25, (1..20).toList()))
        repository.setPage(2, weekPage(25, emptyList()))
        val source = WeekComicPagingSource(
            repository,
            WeekFilter(categoryId = "issue-1", typeId = "manga"),
        )

        val first = loadPage(source) as PagingSource.LoadResult.Page
        assertEquals(2, first.nextKey)

        val second = loadPage(source, key = 2) as PagingSource.LoadResult.Page
        assertTrue(second.data.isEmpty())
        assertNull(second.nextKey)
    }

    @Test
    fun stopsWhenRepeatedPageAddsNoNewItems() {
        val repository = FakeWeekRepository()
        repository.setPage(1, weekPage(60, (1..20).toList()))
        repository.setPage(2, weekPage(60, (1..20).toList()))
        val source = WeekComicPagingSource(
            repository,
            WeekFilter(categoryId = "issue-1", typeId = "manga"),
        )

        val first = loadPage(source) as PagingSource.LoadResult.Page
        assertEquals(2, first.nextKey)

        val repeated = loadPage(source, key = 2) as PagingSource.LoadResult.Page
        assertTrue(repeated.data.isEmpty())
        assertNull(repeated.nextKey)
    }

    @Test
    fun deduplicatesOverlappingPagesAndStopsAtTotal() {
        val repository = FakeWeekRepository()
        repository.setPage(1, weekPage(30, (1..20).toList()))
        repository.setPage(2, weekPage(30, (11..30).toList()))
        val source = WeekComicPagingSource(
            repository,
            WeekFilter(categoryId = "issue-1", typeId = "manga"),
        )

        val first = loadPage(source) as PagingSource.LoadResult.Page
        assertEquals(2, first.nextKey)

        val second = loadPage(source, key = 2) as PagingSource.LoadResult.Page
        assertEquals((21..30).toList(), second.data.map { it.id })
        assertNull(second.nextKey)
    }

    @Test
    fun continuesPastShortServerPagesUntilAccumulatedTotal() {
        val repository = FakeWeekRepository()
        repository.setPage(1, weekPage(30, (1..10).toList()))
        repository.setPage(2, weekPage(30, (11..20).toList()))
        repository.setPage(3, weekPage(30, (21..30).toList()))
        val source = WeekComicPagingSource(
            repository,
            WeekFilter(categoryId = "issue-1", typeId = "manga"),
        )

        val first = loadPage(source) as PagingSource.LoadResult.Page
        assertEquals((1..10).toList(), first.data.map { it.id })
        assertEquals(2, first.nextKey)

        val second = loadPage(source, key = 2) as PagingSource.LoadResult.Page
        assertEquals((11..20).toList(), second.data.map { it.id })
        assertEquals(3, second.nextKey)

        val third = loadPage(source, key = 3) as PagingSource.LoadResult.Page
        assertEquals((21..30).toList(), third.data.map { it.id })
        assertNull(third.nextKey)
    }

    @Test
    fun usesServerReportedCurrentPageForPagingKeys() {
        val repository = FakeWeekRepository()
        repository.setPage(1, weekPage(60, (1..20).toList(), currentPage = 4))
        val source = WeekComicPagingSource(
            repository,
            WeekFilter(categoryId = "issue-1", typeId = "manga"),
        )

        val page = loadPage(source) as PagingSource.LoadResult.Page

        assertEquals((1..20).toList(), page.data.map { it.id })
        assertEquals(3, page.prevKey)
        assertEquals(5, page.nextKey)
    }

    @Test
    fun exposesServerTotalForBatchPaging() {
        val repository = FakeWeekRepository()
        repository.setPage(1, weekPage(25, (1..20).toList(), currentPage = 1))
        val source = WeekComicPagingSource(
            repository,
            WeekFilter(categoryId = "issue-1", typeId = "manga"),
        )

        loadPage(source) as PagingSource.LoadResult.Page

        assertEquals(25, source.remoteTotalCount)
    }

    @Test
    fun stopsWhenServerReportsZeroTotal() {
        val repository = FakeWeekRepository()
        repository.setPage(1, weekPage(0, (1..20).toList(), currentPage = 1))
        val source = WeekComicPagingSource(
            repository,
            WeekFilter(categoryId = "issue-1", typeId = "manga"),
        )

        val page = loadPage(source) as PagingSource.LoadResult.Page

        assertEquals((1..20).toList(), page.data.map { it.id })
        assertNull(page.nextKey)
    }

    @Test
    fun treatsNegativeServerTotalAsUnknown() {
        val repository = FakeWeekRepository()
        repository.setPage(1, weekPage(-1, (1..20).toList(), currentPage = 1))
        repository.setPage(2, weekPage(-1, emptyList(), currentPage = 2))
        val source = WeekComicPagingSource(
            repository,
            WeekFilter(categoryId = "issue-1", typeId = "manga"),
        )

        val first = loadPage(source) as PagingSource.LoadResult.Page
        assertEquals(2, first.nextKey)

        val second = loadPage(source, key = 2) as PagingSource.LoadResult.Page
        assertNull(second.nextKey)
    }

    @Test
    fun fallsBackToRequestedPageWhenServerCurrentPageIsInvalid() {
        val repository = FakeWeekRepository()
        repository.setPage(1, weekPage(60, (1..20).toList(), currentPage = 0))
        val source = WeekComicPagingSource(
            repository,
            WeekFilter(categoryId = "issue-1", typeId = "manga"),
        )

        val page = loadPage(source) as PagingSource.LoadResult.Page

        assertEquals((1..20).toList(), page.data.map { it.id })
        assertNull(page.prevKey)
        assertEquals(2, page.nextKey)
    }

    @Test
    fun duplicatePageInsideFirstBatchStopsBatchPaging() = runBlocking {
        val repository = FakeWeekRepository()
        repository.setPage(1, weekPage(25, (1..20).toList()))
        repository.setPage(2, weekPage(25, (1..20).toList()))
        val batchSource = ComicBatchPagingSource(
            WeekComicPagingSource(
                repository,
                WeekFilter(categoryId = "issue-1", typeId = "manga"),
            )
        )

        val page = batchSource.load(
            PagingSource.LoadParams.Refresh(
                key = null,
                loadSize = 40,
                placeholdersEnabled = false,
            )
        ) as PagingSource.LoadResult.Page

        assertEquals((1..20).toList(), page.data.map { it.id })
        assertNull(page.nextKey)
        assertEquals(listOf(1, 2), repository.requests.map { it.first })
    }

    private fun loadPage(
        source: WeekComicPagingSource,
        key: Int? = null,
    ): PagingSource.LoadResult<Int, Comic> = runBlocking {
        source.load(
            PagingSource.LoadParams.Refresh(
                key = key,
                loadSize = 20,
                placeholdersEnabled = false,
            )
        )
    }

    private fun weekPage(
        total: Int,
        ids: List<Int>,
        currentPage: Int? = null,
    ): NetWorkResult<WeekRecommendComicResponse> = NetWorkResult.Success(
        WeekRecommendComicResponse(
            total = total,
            list = ids.map { id ->
                WeekRecommendComicResponse.ListItem(
                    id = id.toString(),
                    author = "author",
                    description = "",
                    name = "Comic $id",
                    image = "",
                    category = WeekRecommendComicResponse.ListItem.Category(null, "category"),
                    category_sub = WeekRecommendComicResponse.ListItem.Category(null, "sub"),
                    liked = false,
                    is_favorite = false,
                    update_at = 0,
                    tags = null,
                )
            },
            current_page = currentPage,
        )
    )

    private class FakeWeekRepository : ComicRepository {
        val requests = mutableListOf<Triple<Int, String, String>>()
        private val pages = mutableMapOf<Int, NetWorkResult<WeekRecommendComicResponse>>()
        var failure: String? = null

        fun setPage(page: Int, result: NetWorkResult<WeekRecommendComicResponse>) {
            pages[page] = result
        }

        override suspend fun getWeekRecommendComicList(
            page: Int,
            categoryId: String,
            typeId: String,
        ): NetWorkResult<WeekRecommendComicResponse> {
            requests += Triple(page, categoryId, typeId)
            failure?.let { return NetWorkResult.Error(it) }
            return pages[page] ?: NetWorkResult.Success(
                WeekRecommendComicResponse(total = 0, list = emptyList())
            )
        }

        override suspend fun getComicDetail(id: Int): NetWorkResult<ComicDetailResponse> = unused()
        override suspend fun likeComic(id: Int): NetWorkResult<LikeComicResponse> = unused()
        override suspend fun collectComic(id: Int): NetWorkResult<CollectComicResponse> = unused()
        override suspend fun unCollectComic(id: Int): NetWorkResult<CollectComicResponse> = unused()
        override suspend fun getHomeSwiperComicList(): NetWorkResult<List<HomeSwiperComicListItemResponse>> = unused()
        override suspend fun getHomeCategoryComicList(
            categoryId: String,
            page: Int,
        ): NetWorkResult<List<HomeSwiperComicListItemResponse.ListItem>> = unused()

        override suspend fun getComicPicList(id: Int, shunt: String): NetWorkResult<ComicPicListResponse> = unused()
        override suspend fun downloadImageBytes(comicId: Int, imageIndex: Int): ByteArray? = unused()
        override suspend fun getComicList(
            page: Int,
            order: ComicSearchOrderFilter,
            searchContent: String,
        ): NetWorkResult<ComicListResponse> = unused()

        override suspend fun getComicTagRankList(
            page: Int,
            tagName: String,
            period: ComicRankPeriod,
        ): NetWorkResult<ComicListResponse> = unused()

        override suspend fun getComicCategoryRankList(
            page: Int,
            category: ComicRankCategory,
            period: ComicRankPeriod,
        ): NetWorkResult<ComicListResponse> = unused()

        override suspend fun getWeekData(): NetWorkResult<WeekResponse> = unused()
        override suspend fun getCommentList(page: Int, comicId: Int): NetWorkResult<CommentListResponse> = unused()
        override suspend fun comment(
            content: String,
            comicId: Int,
            commentId: Int?,
        ): NetWorkResult<CommentComicResponse> = unused()

        override suspend fun likeComment(commentId: Int): NetWorkResult<CommentComicResponse> = unused()
        override suspend fun deleteComment(commentId: Int): NetWorkResult<Unit> = unused()
        override suspend fun createFavoriteFolder(name: String): NetWorkResult<Unit> = unused()
        override suspend fun deleteFavoriteFolder(folderId: String): NetWorkResult<Unit> = unused()
        override suspend fun renameFavoriteFolder(folderId: String, newName: String): NetWorkResult<Unit> = unused()
        override suspend fun moveComicToFolder(comicId: Int, folderId: String): NetWorkResult<Unit> = unused()
        override suspend fun getComicIdsByTag(tagName: String, maxPages: Int): Set<Int> = unused()

        private fun unused(): Nothing = throw UnsupportedOperationException("Unused fake repository method")
    }
}
