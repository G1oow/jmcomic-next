package com.par9uet.jm.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.par9uet.jm.store.UserManager
import com.par9uet.jm.ui.components.Comment
import com.par9uet.jm.ui.components.CommentSkeleton
import com.par9uet.jm.ui.components.CommonScaffold
import com.par9uet.jm.ui.components.PullRefreshAndLoadMoreGrid
import com.par9uet.jm.ui.viewModel.UserViewModel
import com.par9uet.jm.utils.canDeleteComment
import org.koin.compose.getKoin
import org.koin.compose.viewmodel.koinActivityViewModel

@Composable
private fun UserHistoryCommentSkeleton() {
    Column(
        modifier = Modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        for (i in 0 until 10) {
            key(i) {
                CommentSkeleton()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserHistoryCommentScreen(
    userViewModel: UserViewModel = koinActivityViewModel(),
    userManager: UserManager = getKoin().get(),
) {
    val historyCommentLazyPagingItems = userViewModel.historyCommentPager.collectAsLazyPagingItems()
    val userState by userManager.userState.collectAsState()
    val currentUserId = userState.data?.id ?: 0
    val navController = LocalMainNavController.current
    var deleteTarget by remember { mutableStateOf<com.par9uet.jm.data.models.Comment?>(null) }

    CommonScaffold(title = "我的评论") {
        PullToRefreshBox(
            isRefreshing = historyCommentLazyPagingItems.loadState.refresh is LoadState.Loading,
            state = rememberPullToRefreshState(),
            onRefresh = historyCommentLazyPagingItems::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            if (historyCommentLazyPagingItems.loadState.refresh is LoadState.Loading && historyCommentLazyPagingItems.itemCount == 0) {
                UserHistoryCommentSkeleton()
            } else {
                PullRefreshAndLoadMoreGrid(
                    modifier = Modifier.fillMaxSize(),
                    lazyPagingItems = historyCommentLazyPagingItems,
                    key = { "${it.comicId}:${it.sourceChapterId}:${it.id}:${it.time}:${it.content.hashCode()}" },
                    columns = GridCells.Fixed(1),
                    enablePullRefresh = false,
                    emptyText = "暂无评论",
                ) { comment ->
                    val canDelete = canDeleteComment(comment.userId, currentUserId)
                    Comment(
                        comment = comment,
                        showSource = true,
                        onClick = if (comment.comicId > 0) {
                            { navController.navigate("comicDetail/${comment.comicId}") }
                        } else {
                            null
                        },
                        action = if (canDelete) {
                            {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = { deleteTarget = comment }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = "删除评论",
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("删除")
                                    }
                                }
                            }
                        } else {
                            null
                        }
                    )
                }
            }
        }
    }

    val target = deleteTarget
    if (target != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("删除评论") },
            text = { Text("确定删除这条评论吗？") },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    userViewModel.deleteHistoryComment(target.id) { success ->
                        if (success) {
                            historyCommentLazyPagingItems.refresh()
                        }
                    }
                }) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("取消")
                }
            }
        )
    }
}
