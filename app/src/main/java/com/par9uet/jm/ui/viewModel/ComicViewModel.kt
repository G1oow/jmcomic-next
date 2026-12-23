package com.par9uet.jm.ui.viewModel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.cachedIn
import com.par9uet.jm.data.models.Comic
import com.par9uet.jm.data.models.ComicSearchOrderFilter
import com.par9uet.jm.data.models.ComicRankCategory
import com.par9uet.jm.data.models.ComicRankPeriod
import com.par9uet.jm.data.models.ComicRankingFilter
import com.par9uet.jm.data.models.HomeComicSwiperItem
import com.par9uet.jm.data.models.WeekData
import com.par9uet.jm.repository.ComicRepository
import com.par9uet.jm.repository.ComicTagFilter
import com.par9uet.jm.retrofit.model.HomeSwiperComicListItemResponse
import com.par9uet.jm.retrofit.model.NetWorkResult
import com.par9uet.jm.retrofit.model.WeekResponse
import com.par9uet.jm.retrofit.model.toComic
import com.par9uet.jm.store.LocalSettingManager
import com.par9uet.jm.ui.models.CommonUIState
import com.par9uet.jm.ui.pagingSource.SearchComicFilter
import com.par9uet.jm.ui.pagingSource.comicPagingFlow
import com.par9uet.jm.ui.pagingSource.normalizedForApiSource
import com.par9uet.jm.ui.pagingSource.withSearchQuery
import com.par9uet.jm.ui.pagingSource.SearchComicPagingSource
import com.par9uet.jm.ui.pagingSource.ComicRankingPagingSource
import com.par9uet.jm.ui.pagingSource.WeekComicPagingSource
import com.par9uet.jm.ui.pagingSource.WeekFilter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job

class ComicViewModel(
    private val comicRepository: ComicRepository,
    private val localSettingManager: LocalSettingManager,
    private val comicTagFilter: ComicTagFilter,
) : ViewModel() {
    data class HomeComicUIState(
        val isLoading: Boolean = true,
        val isError: Boolean = false,
        val list: List<HomeComicSwiperItem> = listOf(),
        val errorMsg: String? = null,
        val loadingMoreCategoryId: String? = null,
        val loadMoreErrorCategoryId: String? = null,
        val loadMoreErrorMsg: String? = null,
    )

    private val _homeComicState = MutableStateFlow(HomeComicUIState())
    val homeComicState = _homeComicState.asStateFlow()
    private var homeJob: Job? = null
    private var homeLoadMoreJob: Job? = null
    private var homeSource: String? = null
    fun getHomeComic(forceRefresh: Boolean = true) {
        val source = localSettingManager.localSettingState.value.comicApiSource
        if (!forceRefresh && homeSource == source &&
            (homeJob?.isActive == true || _homeComicState.value.list.isNotEmpty())
        ) return
        homeJob?.cancel()
        homeLoadMoreJob?.cancel()
        homeLoadMoreJob = null
        homeSource = source
        homeJob = viewModelScope.launch {
            _homeComicState.update {
                it.copy(
                    isLoading = true,
                    isError = false,
                    errorMsg = "",
                    loadingMoreCategoryId = null,
                    loadMoreErrorCategoryId = null,
                    loadMoreErrorMsg = null,
                )
            }
            when (val data = comicRepository.getHomeSwiperComicList { firstContent ->
                _homeComicState.update { state ->
                    if (state.list.isEmpty()) state.copy(
                        list = firstContent.map { it.toHomeComicSwiperItem() },
                        isError = false,
                    ) else state
                }
            }) {
                is NetWorkResult.Error -> {
                    _homeComicState.update {
                        it.copy(isError = true, errorMsg = data.message)
                    }
                }

                is NetWorkResult.Success<List<HomeSwiperComicListItemResponse>> -> {
                    _homeComicState.update {
                        it.copy(list = data.data.map { item -> item.toHomeComicSwiperItem() })
                    }
                }
            }
            _homeComicState.update {
                it.copy(isLoading = false)
            }
        }
    }

    /**
     * 首页分类滑到底时追加下一页。只有带 nextPage 的分类（内置 API 的分类 / 榜单查询）
     * 才会请求；接口返回空或全是已加载项时视为没有更多，置空 nextPage 停止继续请求。
     */
    fun loadMoreHomeComic(categoryId: String, force: Boolean = false) {
        val state = _homeComicState.value
        if (state.isLoading || state.loadingMoreCategoryId != null) return
        // 失败后等待用户点「重试」再请求，避免滚动触发反复打失败接口。
        if (!force && state.loadMoreErrorCategoryId == categoryId) return
        val category = state.list.firstOrNull { it.id == categoryId } ?: return
        val page = category.nextPage ?: return
        homeLoadMoreJob?.cancel()
        _homeComicState.update {
            it.copy(
                loadingMoreCategoryId = categoryId,
                loadMoreErrorCategoryId = null,
                loadMoreErrorMsg = null,
            )
        }
        homeLoadMoreJob = viewModelScope.launch {
            when (val result = comicRepository.getHomeCategoryComicList(categoryId, page)) {
                is NetWorkResult.Error -> _homeComicState.update {
                    if (it.loadingMoreCategoryId != categoryId) {
                        it
                    } else {
                        it.copy(
                            loadingMoreCategoryId = null,
                            loadMoreErrorCategoryId = categoryId,
                            loadMoreErrorMsg = result.message,
                        )
                    }
                }

                is NetWorkResult.Success<List<HomeSwiperComicListItemResponse.ListItem>> -> _homeComicState.update { current ->
                    val target = current.list.firstOrNull { it.id == categoryId }
                    if (target == null) {
                        current.copy(loadingMoreCategoryId = null)
                    } else {
                        val loadedIds = target.list.mapTo(mutableSetOf()) { it.id }
                        val fresh = result.data.map { it.toComic() }.filter { loadedIds.add(it.id) }
                        current.copy(
                            list = current.list.map { item ->
                                if (item.id == categoryId) {
                                    item.copy(
                                        list = item.list + fresh,
                                        nextPage = if (fresh.isEmpty()) null else page + 1,
                                    )
                                } else {
                                    item
                                }
                            },
                            loadingMoreCategoryId = null,
                            loadMoreErrorCategoryId = null,
                            loadMoreErrorMsg = null,
                        )
                    }
                }
            }
        }
    }

    /**
     * 列表接口不返回标签时（首页分类、相关本子），只能靠详情校验发现命中屏蔽标签的漫画。
     * 这里按访问到的列表累积校验结果：只有 allowedIds 里的漫画会被渲染，
     * 详情暂时取不到的漫画先放行，避免网络抖动把整页吞掉。
     */
    data class BlockedTagFilterState(
        val signature: String = "",
        val allowedIds: Set<Int> = emptySet(),
        val blockedIds: Set<Int> = emptySet(),
    )

    private val _blockedTagFilterState = MutableStateFlow(BlockedTagFilterState())
    val blockedTagFilterState = _blockedTagFilterState.asStateFlow()
    private val blockedTagFilterInFlight = mutableSetOf<Int>()
    private var blockedTagFilterJob: Job? = null

    fun resolveBlockedTags(comics: List<Comic>) {
        val setting = localSettingManager.localSettingState.value
        val blockedTags = setting.blockedTagList
        val source = "${setting.comicApiSource}|${setting.api}"
        val signature = "$source#${blockedTags.joinToString("\u0001")}"
        if (_blockedTagFilterState.value.signature != signature) {
            blockedTagFilterJob?.cancel()
            blockedTagFilterInFlight.clear()
            _blockedTagFilterState.value = BlockedTagFilterState(signature = signature)
        }
        if (blockedTags.isEmpty() || comics.isEmpty()) return
        val state = _blockedTagFilterState.value
        val pending = comics.distinctBy { it.id }.filter { comic ->
            comic.id !in state.allowedIds &&
                comic.id !in state.blockedIds &&
                comic.id !in blockedTagFilterInFlight
        }
        if (pending.isEmpty()) return
        val pendingIds = pending.map { it.id }.toSet()
        blockedTagFilterInFlight += pendingIds
        blockedTagFilterJob = viewModelScope.launch {
            val result = comicTagFilter.filter(
                candidates = pending,
                excludedTags = blockedTags,
                source = source,
            )
            blockedTagFilterInFlight -= pendingIds
            if (_blockedTagFilterState.value.signature != signature) return@launch
            val allowed = result.comics.map { it.id }.toSet() + result.unresolvedIds
            _blockedTagFilterState.update {
                it.copy(
                    allowedIds = it.allowedIds + allowed,
                    blockedIds = it.blockedIds + (pendingIds - allowed),
                )
            }
        }
    }

    private val _searchComicFilterState = MutableStateFlow(SearchComicFilter())
    val searchComicFilterState = _searchComicFilterState.asStateFlow()
    private val _searchComicIdState = MutableStateFlow<Int?>(null)
    val searchComicIdState = _searchComicIdState.asStateFlow()

    val searchComicPager = comicPagingFlow(
        filters = combine(_searchComicFilterState, localSettingManager.localSettingState) { filter, setting ->
            filter.copy(
                excludedTags = setting.blockedTagList,
                apiSource = "${setting.comicApiSource}|${setting.api}",
            ).normalizedForApiSource(setting.comicApiSource)
        },
    ) { filter ->
        SearchComicPagingSource(
            comicRepository = comicRepository,
            filter = filter,
            onFindSingleComicId = { id -> _searchComicIdState.value = id },
            tagFilter = comicTagFilter,
            tagSource = filter.apiSource,
        )
    }.cachedIn(viewModelScope)

    fun changeSearchComicOrderFilter(order: ComicSearchOrderFilter) {
        _searchComicIdState.update { null }
        _searchComicFilterState.update {
            it.copy(
                order = order
            )
        }
    }

    fun changeSearchYearFilter(year: Int?) {
        _searchComicIdState.update { null }
        _searchComicFilterState.update {
            it.copy(year = year)
        }
    }

    fun changeSearchMonthFilter(month: Int?) {
        _searchComicIdState.update { null }
        _searchComicFilterState.update {
            it.copy(month = month)
        }
    }

    fun normalizeSearchFilterForApiSource(comicApiSource: String) {
        val current = _searchComicFilterState.value
        val normalized = current.normalizedForApiSource(comicApiSource)
        if (normalized == current) return
        _searchComicIdState.update { null }
        _searchComicFilterState.value = normalized
    }

    fun changeSearchComicContent(searchContent: String) {
        _searchComicIdState.update { null }
        _searchComicFilterState.update { current ->
            current.withSearchQuery(searchContent, current.mainTag)
        }
    }

    fun changeSearchComicContent(
        searchContent: String,
        mainTag: Int = 0,
    ) {
        _searchComicIdState.update { null }
        _searchComicFilterState.update { current ->
            current.withSearchQuery(searchContent, mainTag)
        }
    }

    fun consumeSearchComicId() {
        _searchComicIdState.update { null }
    }

    private val _comicRankingFilterState = MutableStateFlow<ComicRankingFilter?>(null)
    val comicRankingFilterState = _comicRankingFilterState.asStateFlow()

    val comicRankingPager = comicPagingFlow(
        filters = combine(
            _comicRankingFilterState.filterNotNull(),
            localSettingManager.localSettingState,
        ) { filter, setting -> Triple(filter, setting.blockedTagList.distinct(), setting.comicApiSource) },
    ) { (filter, blockedTags, _) ->
        ComicRankingPagingSource(comicRepository, filter, blockedTags)
    }.cachedIn(viewModelScope)

    fun setComicRankingFilter(
        tagName: String,
        category: ComicRankCategory?,
        period: ComicRankPeriod,
    ) {
        _comicRankingFilterState.value = ComicRankingFilter(
            tagName = tagName,
            category = category,
            period = period,
        )
    }

    private val _weekDataState = MutableStateFlow(CommonUIState<WeekData>())
    val weekDataState = _weekDataState.asStateFlow()
    fun getWeekData() {
        viewModelScope.launch {
            _weekDataState.update {
                it.copy(
                    isLoading = true,
                    isError = false,
                    errorMsg = ""
                )
            }
            when (val data = comicRepository.getWeekData()) {
                is NetWorkResult.Error -> {
                    _weekDataState.update {
                        it.copy(isError = true, errorMsg = data.message)
                    }
                }

                is NetWorkResult.Success<WeekResponse> -> {
                    val d = data.data.toWeekData()
                    _weekDataState.update {
                        it.copy(data = d)
                    }
                    if (d.categoryList.isNotEmpty()) {
                        _weekFilterState.update {
                            it.copy(categoryId = d.categoryList[0].first)
                        }
                    }
                    if (d.typeList.isNotEmpty()) {
                        _weekFilterState.update {
                            it.copy(typeId = d.typeList[0].first)
                        }
                    }
                }
            }
            _weekDataState.update {
                it.copy(isLoading = false)
            }
        }
    }

    private val _weekFilterState = MutableStateFlow(WeekFilter())
    val weekFilterState = _weekFilterState.asStateFlow()

    val weekComicPager = comicPagingFlow(
        filters = combine(_weekFilterState, localSettingManager.localSettingState) { filter, setting ->
            Triple(
                filter,
                setting.blockedTagList.distinct(),
                "${setting.comicApiSource}|${setting.api}",
            )
        },
    ) { (filter, blockedTags, source) ->
        WeekComicPagingSource(
            comicRepository = comicRepository,
            filter = filter,
            blockedTagList = blockedTags,
            tagFilter = comicTagFilter,
            tagSource = source,
        )
    }.cachedIn(viewModelScope)

    fun changeWeekCategoryFilter(categoryId: String?) {
        _weekFilterState.update {
            it.copy(
                categoryId = categoryId
            )
        }
    }

    fun changeWeekTypeFilter(typeId: String?) {
        _weekFilterState.update {
            it.copy(
                typeId = typeId
            )
        }
    }
}
