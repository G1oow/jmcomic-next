package com.par9uet.jm.ui.pagingSource

import com.par9uet.jm.data.models.COMIC_API_SOURCE_NETWORK
import com.par9uet.jm.data.models.Comic
import com.par9uet.jm.data.models.ComicSearchOrderFilter
import com.par9uet.jm.data.models.ComicSearchRequest
import com.par9uet.jm.network.TIMED_WEB_PAGE_SIZE
import com.par9uet.jm.repository.ComicRepository
import com.par9uet.jm.repository.ComicTagFilter
import com.par9uet.jm.retrofit.model.ComicListResponse
import com.par9uet.jm.retrofit.model.NetWorkResult
import com.par9uet.jm.utils.filterBlockedTags
import com.par9uet.jm.utils.normalizeSearchExcludedTags
import com.par9uet.jm.utils.parseSearchSyntax

data class SearchComicFilter(
    val order: ComicSearchOrderFilter = ComicSearchOrderFilter.NEWEST,
    val searchContent: String = "",
    val excludedTags: List<String> = emptyList(),
    val mainTag: Int = 0,
    val apiSource: String = "",
    val year: Int? = null,
    val month: Int? = null,
)

class SearchComicPagingSource(
    private val comicRepository: ComicRepository,
    private val filter: SearchComicFilter,
    private val onFindSingleComicId: (id: Int?) -> Unit = {},
    private val tagFilter: ComicTagFilter? = null,
    private val tagSource: String = "default",
) : ComicRemotePagingSource() {
    override val hasLocalFilters: Boolean get() = filter.excludedTags.isNotEmpty()
    override val remotePageSize: Int
        get() {
            val request = ComicSearchRequest.from(
                buildSearchQuery(filter.searchContent, normalizeSearchExcludedTags(filter.excludedTags)),
                filter.mainTag,
                filter.order,
            )
            val usesTimedWebSearch = request.usesTimedWebSearch(filter.year, filter.month)
            return if (usesTimedWebSearch) TIMED_WEB_PAGE_SIZE else 80
        }
    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Comic> {
        val currentPage = params.key ?: 1
        val excludedTags = normalizeSearchExcludedTags(filter.excludedTags)
        val searchQuery = buildSearchQuery(filter.searchContent, excludedTags)
        return when (val data =
            comicRepository.getComicListWithMainTag(
                page = currentPage,
                order = filter.order,
                searchContent = searchQuery,
                mainTag = filter.mainTag,
                year = filter.year,
                month = filter.month,
            )) {
            is NetWorkResult.Error -> {
                LoadResult.Error(Exception(data.message))
            }

            is NetWorkResult.Success<ComicListResponse> -> {
                if (data.data.redirect_aid != null) {
                    val redirectId = data.data.redirect_aid.toInt()
                    val allowed = if (excludedTags.isEmpty()) {
                        true
                    } else {
                        (tagFilter ?: ComicTagFilter(comicRepository::getComicDetail))
                            .filter(
                                candidates = listOf(Comic.create(redirectId, "", emptyList())),
                                excludedTags = excludedTags,
                                source = tagSource,
                            )
                            .comics
                            .isNotEmpty()
                    }
                    if (currentPage == 1) {
                        onFindSingleComicId(redirectId.takeIf { allowed })
                    }
                    LoadResult.Page(
                        data = listOf(),
                        prevKey = null,
                        nextKey = null
                    )
                } else {
                    if (currentPage == 1) onFindSingleComicId(null)
                    val list = filterExcludedComics(data.data.toComicList(), excludedTags)
                    remotePage(
                        page = currentPage,
                        data = list,
                        remoteCount = data.data.content.size,
                        total = data.data.total.toIntOrNull(),
                    )
                }
            }
        }
    }

    private suspend fun filterExcludedComics(
        candidates: List<Comic>,
        excludedTags: List<String>
    ): List<Comic> {
        if (candidates.isEmpty() || excludedTags.isEmpty()) return candidates

        val list = candidates.filterBlockedTags(excludedTags)
        if (excludedTags.size <= 1 || list.isEmpty()) return list

        return (tagFilter ?: ComicTagFilter(comicRepository::getComicDetail))
            .filter(list, excludedTags, tagSource)
            .comics
    }

    private fun buildSearchQuery(searchContent: String, excludedTags: List<String>): String {
        val baseQuery = searchContent.trim().replace(Regex("\\s+"), " ")
        // 搜索框里手写的 -标签 与全局屏蔽标签可能重复，拼接前先去重
        val inlineExcludes = parseSearchSyntax(baseQuery).excludes.map { it.lowercase() }.toSet()
        val blockedQuery = excludedTags
            .filterNot { it.lowercase() in inlineExcludes }
            .joinToString(" ") { tag -> "-$tag" }
        return listOf(baseQuery, blockedQuery)
            .filter { it.isNotBlank() }
            .joinToString(" ")
    }

}

internal fun SearchComicFilter.withSearchQuery(
    searchContent: String,
    mainTag: Int,
): SearchComicFilter {
    val queryChanged = this.searchContent != searchContent || this.mainTag != mainTag
    return copy(
        searchContent = searchContent,
        mainTag = mainTag,
        year = if (queryChanged) null else year,
        month = if (queryChanged) null else month,
    )
}

internal fun SearchComicFilter.normalizedForApiSource(comicApiSource: String): SearchComicFilter {
    if (comicApiSource != COMIC_API_SOURCE_NETWORK) return this
    return copy(
        order = if (order == ComicSearchOrderFilter.OLDEST) ComicSearchOrderFilter.NEWEST else order,
        year = null,
        month = null,
    )
}
