package com.par9uet.jm.ui.pagingSource

import com.par9uet.jm.data.models.COMIC_API_SOURCE_BUILTIN
import com.par9uet.jm.data.models.COMIC_API_SOURCE_MIXED
import com.par9uet.jm.data.models.COMIC_API_SOURCE_NETWORK
import com.par9uet.jm.data.models.ComicSearchOrderFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchComicFilterTest {
    @Test
    fun changingQueryResetsYearAndMonthButKeepsSort() {
        val filter = SearchComicFilter(
            order = ComicSearchOrderFilter.OLDEST,
            searchContent = "artist",
            mainTag = 3,
            year = 2025,
            month = 4,
        )
        val changed = filter.withSearchQuery("artist 2", 3)
        assertEquals("artist 2", changed.searchContent)
        assertEquals(ComicSearchOrderFilter.OLDEST, changed.order)
        assertNull(changed.year)
        assertNull(changed.month)
    }

    @Test
    fun sameQueryKeepsYearAndMonth() {
        val filter = SearchComicFilter(
            searchContent = "artist",
            mainTag = 3,
            year = 2025,
            month = 4,
        )
        val same = filter.withSearchQuery("artist", 3)
        assertEquals(2025, same.year)
        assertEquals(4, same.month)
    }

    @Test
    fun changingMainTagResetsYearAndMonthButKeepsSort() {
        val filter = SearchComicFilter(
            order = ComicSearchOrderFilter.OLDEST,
            searchContent = "artist",
            mainTag = 0,
            year = 2025,
            month = 4,
        )
        val changed = filter.withSearchQuery("artist", 3)
        assertEquals(3, changed.mainTag)
        assertEquals(ComicSearchOrderFilter.OLDEST, changed.order)
        assertNull(changed.year)
        assertNull(changed.month)
    }

    @Test
    fun networkSourceKeepsNonOldestSortButClearsDateFilters() {
        val filter = SearchComicFilter(
            order = ComicSearchOrderFilter.WEEK_RANK,
            year = 2025,
            month = 4,
        )
        val normalized = filter.normalizedForApiSource(COMIC_API_SOURCE_NETWORK)
        assertEquals(ComicSearchOrderFilter.WEEK_RANK, normalized.order)
        assertNull(normalized.year)
        assertNull(normalized.month)
    }

    @Test
    fun networkSourceFallsBackOldestAndClearsDateFilters() {
        val filter = SearchComicFilter(
            order = ComicSearchOrderFilter.OLDEST,
            year = 2025,
            month = 4,
        )
        val normalized = filter.normalizedForApiSource(COMIC_API_SOURCE_NETWORK)
        assertEquals(ComicSearchOrderFilter.NEWEST, normalized.order)
        assertNull(normalized.year)
        assertNull(normalized.month)
    }

    @Test
    fun builtinAndMixedSourcesKeepOldestAndDateFilters() {
        val filter = SearchComicFilter(
            order = ComicSearchOrderFilter.OLDEST,
            year = 2025,
            month = 4,
        )
        assertEquals(filter, filter.normalizedForApiSource(COMIC_API_SOURCE_BUILTIN))
        assertEquals(filter, filter.normalizedForApiSource(COMIC_API_SOURCE_MIXED))
    }
}
