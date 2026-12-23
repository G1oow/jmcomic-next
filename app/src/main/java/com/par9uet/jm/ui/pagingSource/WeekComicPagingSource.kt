package com.par9uet.jm.ui.pagingSource

import com.par9uet.jm.data.models.Comic
import com.par9uet.jm.repository.ComicRepository
import com.par9uet.jm.repository.ComicTagFilter
import com.par9uet.jm.retrofit.model.NetWorkResult
import com.par9uet.jm.retrofit.model.WeekRecommendComicResponse
import com.par9uet.jm.utils.filterBlockedTags

data class WeekFilter(
    val categoryId: String? = null,
    val typeId: String? = null,
)

class WeekComicPagingSource(
    private val comicRepository: ComicRepository,
    private val filter: WeekFilter,
    private val blockedTagList: List<String> = listOf(),
    private val tagFilter: ComicTagFilter? = null,
    private val tagSource: String = "default",
) : ComicRemotePagingSource() {
    private val seenComicIds = mutableSetOf<Int>()
    private var uniqueRemoteCount = 0
    override val hasLocalFilters: Boolean get() = blockedTagList.isNotEmpty()

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Comic> {
        val currentPage = (params.key ?: 1).coerceAtLeast(1)
        val categoryId = filter.categoryId
        val typeId = filter.typeId
        if (categoryId.isNullOrBlank() || typeId.isNullOrBlank()) {
            return LoadResult.Error(IllegalStateException("请选择期数与分栏"))
        }
        return when (val data = comicRepository.getWeekRecommendComicList(
            currentPage,
            categoryId,
            typeId
        )) {
            is NetWorkResult.Error -> {
                LoadResult.Error(Exception(data.message))
            }

            is NetWorkResult.Success<WeekRecommendComicResponse> -> {
                val serverComics = data.data.toComicList()
                val pageIds = mutableSetOf<Int>()
                val freshComics = serverComics.filter { comic ->
                    comic.id !in seenComicIds && pageIds.add(comic.id)
                }
                val candidates = freshComics.filterBlockedTags(blockedTagList)
                val list = if (blockedTagList.size > 1 && candidates.isNotEmpty()) {
                    (tagFilter ?: ComicTagFilter(comicRepository::getComicDetail))
                        .filter(candidates, blockedTagList, tagSource)
                        .comics
                } else {
                    candidates
                }
                seenComicIds += pageIds
                uniqueRemoteCount += pageIds.size
                val total = data.data.total.takeIf { it >= 0 }
                val hasMore = serverComics.isNotEmpty() &&
                    pageIds.isNotEmpty() &&
                    (total == null || uniqueRemoteCount < total)
                val serverPage = data.data.current_page?.takeIf { it >= 1 } ?: currentPage
                remotePage(
                    page = serverPage,
                    data = list,
                    remoteCount = serverComics.size,
                    total = total,
                    hasMore = hasMore,
                )
            }
        }
    }

}
