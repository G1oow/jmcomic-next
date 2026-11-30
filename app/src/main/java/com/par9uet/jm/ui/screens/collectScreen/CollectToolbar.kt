package com.par9uet.jm.ui.screens.collectScreen

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import com.par9uet.jm.data.models.CollectComicOrderFilter

/**
 * 收藏页顶部工具条：搜索、收藏夹切换、排序。
 *
 * 它作为网格的 header 项随内容一起滚动，不再用 [androidx.compose.animation.AnimatedVisibility]
 * 在拖动过程中收起：那样会瞬间改变网格高度，让内容在手指拖动时额外上跳/下跳，
 * 观感上像是被加了加速度。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CollectToolbar(
    searchText: String,
    onSearchTextChange: (String) -> Unit,
    activeFilterCount: Int,
    onOpenFilter: () -> Unit,
    folders: Map<String, String>,
    selectedFolderId: Int,
    onSelectFolder: (Int) -> Unit,
    onCreateFolder: () -> Unit,
    onManageFolders: () -> Unit,
    order: CollectComicOrderFilter,
    onOrderChange: (CollectComicOrderFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 0.dp,
        ) {
            Column(
                modifier = Modifier.padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ToolbarSidePadding),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            BasicTextField(
                                value = searchText,
                                onValueChange = onSearchTextChange,
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                decorationBox = { innerTextField ->
                                    if (searchText.isEmpty()) {
                                        Text(
                                            text = "搜索漫画名 / 作者 / 标签",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    innerTextField()
                                },
                            )
                            if (searchText.isNotEmpty()) {
                                IconButton(onClick = { onSearchTextChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "清除")
                                }
                            }
                        }
                    }
                    FilledTonalIconButton(
                        onClick = onOpenFilter,
                        modifier = Modifier.size(48.dp),
                    ) {
                        BadgedBox(
                            badge = {
                                if (activeFilterCount > 0) Badge { Text(activeFilterCount.toString()) }
                            }
                        ) {
                            Icon(
                                Icons.Rounded.FilterList,
                                contentDescription = "筛选",
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = ToolbarSidePadding)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    folders.forEach { (folderId, folderName) ->
                        key(folderId) {
                            FolderChip(
                                folderName = folderName,
                                isSelected = selectedFolderId == folderId.toIntOrNull(),
                                isAll = folderId == "0",
                                onClick = { onSelectFolder(folderId.toIntOrNull() ?: 0) },
                            )
                        }
                    }
                    FilledTonalIconButton(
                        onClick = onCreateFolder,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "新建收藏夹",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    FilledTonalIconButton(
                        onClick = onManageFolders,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Folder,
                            contentDescription = "管理收藏夹",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ToolbarSidePadding, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "排序",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                CollectComicOrderFilter.entries.forEachIndexed { index, item ->
                    SegmentedButton(
                        selected = item == order,
                        onClick = { onOrderChange(item) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index,
                            CollectComicOrderFilter.entries.size,
                        ),
                    ) {
                        Text(item.label)
                    }
                }
            }
        }
        HorizontalDivider()
    }
}

/**
 * 工具条作为网格 header 时，横向留白由网格的 contentPadding 提供，
 * 这里只补足与原来 16.dp 边距的差值。
 */
private val ToolbarSidePadding = 2.dp

@Composable
private fun FolderChip(
    folderName: String,
    isSelected: Boolean,
    isAll: Boolean = false,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = isSelected,
        onClick = onClick,
        label = { Text(folderName) },
        leadingIcon = {
            Icon(
                imageVector = if (isAll) Icons.Rounded.Bookmarks else Icons.Rounded.Folder,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    )
}