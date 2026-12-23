package com.par9uet.jm.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.paging.compose.collectAsLazyPagingItems
import com.par9uet.jm.data.models.WeekData
import com.par9uet.jm.ui.components.Comic
import com.par9uet.jm.ui.components.CommonScaffold
import com.par9uet.jm.ui.components.FilterItem
import com.par9uet.jm.ui.components.PullRefreshAndLoadMoreGrid
import com.par9uet.jm.ui.components.rememberComicListGridState
import com.par9uet.jm.ui.components.SelectDialog
import com.par9uet.jm.ui.components.SelectOption
import com.par9uet.jm.ui.components.adaptiveComicGridCells
import com.par9uet.jm.ui.models.CommonUIState
import com.par9uet.jm.ui.pagingSource.WeekFilter
import com.par9uet.jm.ui.viewModel.ComicViewModel
import org.koin.compose.viewmodel.koinActivityViewModel

@Composable
private fun WeekRecommendLoading() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun WeekRecommendMessage(
    message: String,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.error,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Button(onClick = onRetry) {
            Text("重试")
        }
    }
}

@Composable
private fun ComicWeekCategorySelect(
    category: Pair<String, String>,
    weekDataState: CommonUIState<WeekData>,
    weekFilterState: WeekFilter,
    comicViewModel: ComicViewModel = koinActivityViewModel(),
) {
    var showSelectDialog by remember { mutableStateOf(false) }
    val weekCategoryOptionList by remember(weekDataState) {
        derivedStateOf {
            val list = weekDataState.data?.categoryList ?: listOf()
            list.map { SelectOption(label = it.second, value = it.first) }
        }
    }
    FilterItem(
        label = category.second,
        onClick = {
            showSelectDialog = true
        },
        active = true
    )
    if (showSelectDialog) {
        SelectDialog(
            title = "选择日期",
            value = weekFilterState.categoryId,
            selectOptionList = weekCategoryOptionList,
            onSelect = {
                comicViewModel.changeWeekCategoryFilter(it)
                showSelectDialog = false
            },
            onDismissRequest = {
                showSelectDialog = false
            }
        )
    }
}

@Composable
fun ComicWeekRecommendScreen(
    comicViewModel: ComicViewModel = koinActivityViewModel()
) {
    val weekDataState by comicViewModel.weekDataState.collectAsState()
    val weekFilterState by comicViewModel.weekFilterState.collectAsState()
    val weekRecommendComicPagingItems = comicViewModel.weekComicPager.collectAsLazyPagingItems()
    val comicGridState = rememberComicListGridState(weekFilterState)
    val weekCategoryFilter by remember(weekFilterState) {
        derivedStateOf {
            val categoryList = weekDataState.data?.categoryList ?: listOf()
            categoryList.find { it.first == weekFilterState.categoryId }
        }
    }
    LaunchedEffect(Unit) {
        if (weekDataState.data != null) {
            return@LaunchedEffect
        }
        comicViewModel.getWeekData()
    }
    CommonScaffold(
        title = "每周推荐"
    ) {
        val weekData = weekDataState.data
        when {
            weekDataState.isLoading -> WeekRecommendLoading()

            weekData == null -> {
                if (weekDataState.isError) {
                    WeekRecommendMessage(
                        message = weekDataState.errorMsg?.ifBlank { "每周推荐加载失败，请重试" }
                            ?: "每周推荐加载失败，请重试",
                        onRetry = { comicViewModel.getWeekData() },
                    )
                } else {
                    WeekRecommendLoading()
                }
            }

            weekData.categoryList.isEmpty() || weekData.typeList.isEmpty() -> {
                WeekRecommendMessage(
                    message = if (weekDataState.isError) {
                        weekDataState.errorMsg?.ifBlank { "每周推荐加载失败，请重试" }
                            ?: "每周推荐加载失败，请重试"
                    } else {
                        "当前没有可用的期数或分栏"
                    },
                    onRetry = { comicViewModel.getWeekData() },
                )
            }

            else -> {
                Column {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState())
                        ) {
                            weekData.typeList.forEach { item ->
                                key(item.first) {
                                    FilterItem(
                                        label = item.second,
                                        onClick = {
                                            comicViewModel.changeWeekTypeFilter(item.first)
                                        },
                                        active = weekFilterState.typeId == item.first
                                    )
                                }
                            }
                        }
                        weekCategoryFilter?.let {
                            ComicWeekCategorySelect(
                                category = it,
                                weekDataState = weekDataState,
                                weekFilterState = weekFilterState
                            )
                        }
                    }
                    HorizontalDivider()
                    PullRefreshAndLoadMoreGrid(
                        gridState = comicGridState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        lazyPagingItems = weekRecommendComicPagingItems,
                        key = { it.id },
                        columns = adaptiveComicGridCells(),
                    ) {
                        Comic(it)
                    }
                }
            }
        }
    }
}
