package com.par9uet.jm.repository.impl

import com.par9uet.jm.data.models.ComicRankCategory
import com.par9uet.jm.data.models.ComicSearchOrderFilter
import io.github.jukomu.jmcomic.api.enums.Category
import io.github.jukomu.jmcomic.api.enums.OrderBy
import io.github.jukomu.jmcomic.api.enums.SearchMainTag
import io.github.jukomu.jmcomic.api.enums.TimeOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComicRepositoryImplTest {

    @Test
    fun clampsEmbeddedPageNumbersBelowOne() {
        assertEquals(1, embeddedPageAtLeastOne(0))
        assertEquals(1, embeddedPageAtLeastOne(-3))
        assertEquals(1, embeddedPageAtLeastOne(1))
        assertEquals(4, embeddedPageAtLeastOne(4))
    }

    @Test
    fun mapsOldestSortToEmbeddedOldest() {
        assertEquals(OrderBy.OLDEST, ComicSearchOrderFilter.OLDEST.toEmbeddedOrderBy())
        assertEquals(OrderBy.LATEST, ComicSearchOrderFilter.NEWEST.toEmbeddedOrderBy())
    }

    @Test
    fun networkSearchFallsBackOldestToNewest() {
        assertEquals(ComicSearchOrderFilter.NEWEST, ComicSearchOrderFilter.OLDEST.toNetworkSearchOrder())
        assertEquals(
            ComicSearchOrderFilter.MOST_LIKE_COUNT,
            ComicSearchOrderFilter.MOST_LIKE_COUNT.toNetworkSearchOrder(),
        )
    }

    @Test
    fun buildsEmbeddedSearchQueryWithOrderYearAndMonth() {
        val query = buildEmbeddedSearchQuery(
            page = 0,
            order = ComicSearchOrderFilter.OLDEST,
            searchContent = "tag",
            mainTag = 3,
            year = 2025,
            month = 3,
        )
        assertEquals("tag", query.searchQuery)
        assertEquals(1, query.page)
        assertEquals(OrderBy.OLDEST, query.orderBy)
        assertEquals(TimeOption.ALL, query.timeOption)
        assertEquals(2025, query.year)
        assertEquals(3, query.month)
    }

    @Test
    fun buildsEmbeddedSearchQueryWithoutOptionalDateFilters() {
        val query = buildEmbeddedSearchQuery(
            page = 2,
            order = ComicSearchOrderFilter.WEEK_RANK,
            searchContent = "artist",
            mainTag = SearchMainTag.TAG.value,
        )
        assertEquals(2, query.page)
        assertEquals(OrderBy.MOST_VIEWED, query.orderBy)
        assertEquals(TimeOption.WEEK, query.timeOption)
        assertEquals(SearchMainTag.TAG, query.mainTag)
        assertNull(query.year)
        assertNull(query.month)
    }

    @Test
    fun categoryRankQueryIgnoresYearAndMonthFilters() {
        val query = buildEmbeddedSearchQuery(
            page = 1,
            order = ComicSearchOrderFilter.OLDEST,
            searchContent = "同人",
            mainTag = 3,
            category = ComicRankCategory.DOUJIN,
            year = 2025,
            month = 3,
        )
        assertEquals(Category.DOUJIN, query.category)
        assertEquals(OrderBy.OLDEST, query.orderBy)
        assertNull(query.year)
        assertNull(query.month)
    }

    @Test
    fun rejectsCommentDeletionInNetworkMode() {
        assertEquals(
            "网络API暂不支持删除评论",
            deleteCommentRejectionMessage(commentId = 101, embeddedApi = false),
        )
    }

    @Test
    fun rejectsInvalidCommentIdWhenDeleting() {
        assertEquals("评论 ID 无效", deleteCommentRejectionMessage(commentId = 0, embeddedApi = true))
        assertEquals("评论 ID 无效", deleteCommentRejectionMessage(commentId = -1, embeddedApi = true))
    }

    @Test
    fun allowsValidEmbeddedCommentDeletion() {
        assertNull(deleteCommentRejectionMessage(commentId = 101, embeddedApi = true))
    }
}
