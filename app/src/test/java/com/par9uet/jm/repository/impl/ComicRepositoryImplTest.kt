package com.par9uet.jm.repository.impl

import com.par9uet.jm.data.models.ComicRankCategory
import com.par9uet.jm.data.models.ComicRankPeriod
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
    fun mapsAllSearchOrderFiltersToEmbeddedOrderBy() {
        assertEquals(OrderBy.LATEST, ComicSearchOrderFilter.NEWEST.toEmbeddedOrderBy())
        assertEquals(OrderBy.OLDEST, ComicSearchOrderFilter.OLDEST.toEmbeddedOrderBy())
        assertEquals(OrderBy.MOST_VIEWED, ComicSearchOrderFilter.DAY_RANK.toEmbeddedOrderBy())
        assertEquals(OrderBy.MOST_VIEWED, ComicSearchOrderFilter.WEEK_RANK.toEmbeddedOrderBy())
        assertEquals(OrderBy.MOST_VIEWED, ComicSearchOrderFilter.MONTH_RANK.toEmbeddedOrderBy())
        assertEquals(OrderBy.MOST_VIEWED, ComicSearchOrderFilter.MOST_VIEW_COUNT.toEmbeddedOrderBy())
        assertEquals(OrderBy.MOST_LIKED, ComicSearchOrderFilter.MOST_LIKE_COUNT.toEmbeddedOrderBy())
        assertEquals(OrderBy.MOST_IMAGES, ComicSearchOrderFilter.MOST_PIC_COUNT.toEmbeddedOrderBy())
    }

    @Test
    fun mapsAllRankCategoriesAndPeriodsToEmbeddedEnums() {
        assertEquals(TimeOption.TODAY, ComicRankPeriod.DAY.toEmbeddedTimeOption())
        assertEquals(TimeOption.WEEK, ComicRankPeriod.WEEK.toEmbeddedTimeOption())
        assertEquals(TimeOption.MONTH, ComicRankPeriod.MONTH.toEmbeddedTimeOption())
        assertEquals(Category.DOUJIN, ComicRankCategory.DOUJIN.toEmbeddedCategory())
        assertEquals(Category.SINGLE, ComicRankCategory.SINGLE.toEmbeddedCategory())
        assertEquals(Category.SHORT, ComicRankCategory.SHORT.toEmbeddedCategory())
        assertEquals(Category.OTHER, ComicRankCategory.OTHER.toEmbeddedCategory())
        assertEquals(Category.KOREAN, ComicRankCategory.KOREAN.toEmbeddedCategory())
        assertEquals(Category.AMERICAN, ComicRankCategory.AMERICAN.toEmbeddedCategory())
        assertEquals(Category.COSPLAY, ComicRankCategory.COSPLAY.toEmbeddedCategory())
        assertEquals(Category.IMAGE_3D, ComicRankCategory.IMAGE_3D.toEmbeddedCategory())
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
    fun buildsSiteSearchQueryWithSingleDatePart() {
        val monthOnly = buildEmbeddedSearchQuery(
            page = 1,
            order = ComicSearchOrderFilter.NEWEST,
            searchContent = "artist",
            mainTag = SearchMainTag.SITE_SEARCH.value,
            month = 4,
        )
        assertEquals(SearchMainTag.SITE_SEARCH, monthOnly.mainTag)
        assertNull(monthOnly.year)
        assertEquals(4, monthOnly.month)

        val yearOnly = buildEmbeddedSearchQuery(
            page = 1,
            order = ComicSearchOrderFilter.OLDEST,
            searchContent = "artist",
            mainTag = SearchMainTag.SITE_SEARCH.value,
            year = 2025,
        )
        assertEquals(2025, yearOnly.year)
        assertNull(yearOnly.month)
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
    fun categoryRankQueryClampsPageAndSetsSiteSearchMainTag() {
        val query = buildEmbeddedSearchQuery(
            page = 0,
            order = ComicSearchOrderFilter.WEEK_RANK,
            searchContent = "-excluded",
            mainTag = SearchMainTag.TAG.value,
            category = ComicRankCategory.DOUJIN,
        )
        assertEquals(1, query.page)
        assertEquals(Category.DOUJIN, query.category)
        assertEquals(SearchMainTag.SITE_SEARCH, query.mainTag)
        assertEquals("-excluded", query.searchQuery)
    }

    @Test
    fun rejectsCommentDeletionInNetworkMode() {
        assertEquals(
            "网络API暂不支持删除评论",
            deleteCommentRejectionMessage(commentId = 101, embeddedApi = false),
        )
    }

    @Test
    fun networkRejectionTakesPrecedenceOverInvalidCommentId() {
        assertEquals(
            "网络API暂不支持删除评论",
            deleteCommentRejectionMessage(commentId = 0, embeddedApi = false),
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
