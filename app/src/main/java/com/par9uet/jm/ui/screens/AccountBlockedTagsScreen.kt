package com.par9uet.jm.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.par9uet.jm.data.models.COMIC_API_SOURCE_BUILTIN
import com.par9uet.jm.data.models.COMIC_API_SOURCE_MIXED
import com.par9uet.jm.data.models.TagBlockState
import com.par9uet.jm.data.models.mergeTagBlockOptions
import com.par9uet.jm.store.LocalSettingManager
import com.par9uet.jm.store.UserManager
import com.par9uet.jm.ui.components.CommonScaffold
import com.par9uet.jm.ui.components.LoginRequiredPlaceholder
import com.par9uet.jm.ui.viewModel.AccountBlockedTagsViewModel
import com.par9uet.jm.ui.viewModel.TagBlockSubmitAction
import org.koin.compose.getKoin
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AccountBlockedTagsScreen(
    viewModel: AccountBlockedTagsViewModel = koinViewModel(),
    userManager: UserManager = getKoin().get(),
    localSettingManager: LocalSettingManager = getKoin().get(),
) {
    val mainNavController = LocalMainNavController.current
    val isLogin by userManager.isLoginState.collectAsState(false)
    val localSetting by localSettingManager.localSettingState.collectAsState()
    val supportsAccountBlockedTags = localSetting.comicApiSource == COMIC_API_SOURCE_BUILTIN ||
        localSetting.comicApiSource == COMIC_API_SOURCE_MIXED
    val state by viewModel.state.collectAsState()
    val selectedTags by viewModel.selectedTags.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    val submitError by viewModel.submitError.collectAsState()
    val failedSubmitAction by viewModel.failedSubmitAction.collectAsState()
    var showSaveConfirm by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(isLogin, supportsAccountBlockedTags) {
        if (isLogin && supportsAccountBlockedTags) {
            viewModel.loadState()
        }
    }

    val data = state.data

    CommonScaffold(title = "JM 账号屏蔽标签") {
        when {
            !supportsAccountBlockedTags -> AccountBlockedTagsUnsupported(
                onOpenSettings = { mainNavController.navigate("appLocalSetting") },
            )

            !isLogin -> LoginRequiredPlaceholder(
                message = "登录后可管理 JM 账号级屏蔽标签",
                onLogin = { mainNavController.navigate("login") },
            )

            state.isLoading && data == null -> AccountBlockedTagsLoading()

            data == null -> AccountBlockedTagsError(
                message = state.errorMsg ?: "账号屏蔽标签加载失败",
                onRetry = { viewModel.loadState() },
            )

            else -> AccountBlockedTagsContent(
                data = data,
                selectedTags = selectedTags,
                isLoading = state.isLoading,
                loadError = state.errorMsg?.takeIf { state.isError },
                isSaving = isSaving,
                submitError = submitError,
                onRetryLoad = { viewModel.loadState() },
                onToggleTag = viewModel::toggleTag,
                onRequestSave = { showSaveConfirm = true },
                onRequestClear = { showClearConfirm = true },
                onRetrySubmit = {
                    if (failedSubmitAction == TagBlockSubmitAction.CLEAR) {
                        showClearConfirm = true
                    } else {
                        showSaveConfirm = true
                    }
                },
            )
        }
    }

    if (data != null && showSaveConfirm) {
        AlertDialog(
            onDismissRequest = { if (!isSaving) showSaveConfirm = false },
            title = { Text(if (selectedTags.isEmpty()) "清空账号屏蔽标签" else "保存账号屏蔽标签") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "将用当前选择（${selectedTags.size} 个标签）完整覆盖账号原有选择" +
                            "（原有 ${data.savedTags.size} 个），并可能触发冷却。"
                    )
                    AccountTagBlockPreviewText(data.confirmNextPreview)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isSaving,
                    onClick = {
                        showSaveConfirm = false
                        viewModel.saveSelectedTags()
                    },
                ) { Text("确认保存") }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSaving,
                    onClick = { showSaveConfirm = false },
                ) { Text("取消") }
            },
        )
    }

    if (data != null && showClearConfirm) {
        AlertDialog(
            onDismissRequest = { if (!isSaving) showClearConfirm = false },
            title = { Text("清空账号屏蔽标签") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "将以空列表完整覆盖账号已保存的 ${data.savedTags.size} 个屏蔽标签，" +
                            "并可能触发冷却。"
                    )
                    AccountTagBlockPreviewText(data.confirmNextPreview)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !isSaving,
                    onClick = {
                        showClearConfirm = false
                        viewModel.clearBlockedTags()
                    },
                ) { Text("确认清空") }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSaving,
                    onClick = { showClearConfirm = false },
                ) { Text("取消") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountBlockedTagsContent(
    data: TagBlockState,
    selectedTags: List<String>,
    isLoading: Boolean,
    loadError: String?,
    isSaving: Boolean,
    submitError: String?,
    onRetryLoad: () -> Unit,
    onToggleTag: (String) -> Unit,
    onRequestSave: () -> Unit,
    onRequestClear: () -> Unit,
    onRetrySubmit: () -> Unit,
) {
    val options = remember(data.tagList, data.savedTags) {
        mergeTagBlockOptions(data.tagList, data.savedTags)
    }
    val selectedSet = remember(selectedTags) { selectedTags.toSet() }
    val savedSet = remember(data.savedTags) { data.savedTags.toSet() }
    val canSubmit = data.canEdit && !isSaving && !isLoading
    val canSave = canSubmit && selectedSet.isNotEmpty() && selectedSet != savedSet
    val canClear = canSubmit && savedSet.isNotEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { AccountTagBlockIntroCard() }

        if (!data.canEdit) {
            item { AccountTagBlockLockedCard(data) }
        }

        item { AccountTagBlockPermissionCard(data) }

        if (isLoading) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                    Text(
                        "正在加载最新状态…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (loadError != null && !isLoading) {
            item {
                AccountTagBlockErrorCard(
                    message = loadError,
                    actionLabel = "重试",
                    onAction = onRetryLoad,
                )
            }
        }

        if (submitError != null) {
            item {
                AccountTagBlockErrorCard(
                    message = "操作失败：$submitError，当前选择已保留。",
                    actionLabel = "重试",
                    onAction = onRetrySubmit,
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "可选标签",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "已选 ${selectedTags.size} 个",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (options.isEmpty()) {
            item { AccountTagBlockEmptyCard() }
        } else {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        options.forEach { item ->
                            val selected = item.tag in selectedSet
                            FilterChip(
                                selected = selected,
                                onClick = { onToggleTag(item.tag) },
                                enabled = data.canEdit && !isSaving && !isLoading,
                                label = {
                                    Text(
                                        item.tag,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                leadingIcon = if (selected) {
                                    {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    modifier = Modifier.weight(1f),
                    enabled = canClear,
                    onClick = onRequestClear,
                ) {
                    Icon(
                        Icons.Rounded.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("清空")
                }
                Button(
                    modifier = Modifier.weight(1f),
                    enabled = canSave,
                    onClick = onRequestSave,
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("保存中…")
                    } else {
                        Text("保存")
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountTagBlockIntroCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                Icons.Rounded.CloudSync,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(28.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "服务端账号设置",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "这些屏蔽标签保存在 JM 账号中并由服务端生效，与本地屏蔽标签相互独立；" +
                        "不会自动上传本地列表，也不会修改本机过滤规则。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
private fun AccountTagBlockLockedCard(data: TagBlockState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = if (data.lockReason.isNotBlank()) {
                    "当前不可编辑：${data.lockReason}"
                } else {
                    "当前不可编辑：需要账号解锁、满足等级要求并处于可编辑时间。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun AccountTagBlockPermissionCard(data: TagBlockState) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "账号权限与冷却",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            AccountTagBlockInfoRow(
                label = "编辑权限",
                value = if (data.canEdit) "可编辑" else "不可编辑",
            )
            AccountTagBlockInfoRow(
                label = "账号等级",
                value = "Lv.${data.level} · " +
                    if (data.levelOk) "已满足" else "未满足（需 Lv.${TagBlockState.MIN_EDIT_LEVEL}）",
            )
            AccountTagBlockInfoRow(
                label = "解锁状态",
                value = if (data.unlocked) "已解锁" else "未解锁",
            )
            AccountTagBlockInfoRow(
                label = "锁定原因",
                value = data.lockReason.ifBlank { "无" },
            )
            AccountTagBlockInfoRow(
                label = "下次可编辑时间",
                value = data.nextEditableAt.ifBlank { "无限制" },
            )
            if (data.lastConfirmAt.isNotBlank()) {
                AccountTagBlockInfoRow(
                    label = "上次确认时间",
                    value = data.lastConfirmAt,
                )
            }
            AccountTagBlockInfoRow(
                label = "最近更新",
                value = data.updatedAtDisplay.ifBlank { "暂无" },
            )
            if (data.confirmNextPreview.isNotBlank()) {
                AccountTagBlockInfoRow(
                    label = "下次确认预览",
                    value = data.confirmNextPreview,
                )
            }
        }
    }
}

@Composable
private fun AccountTagBlockInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun AccountTagBlockPreviewText(preview: String) {
    if (preview.isNotBlank()) {
        Text(
            text = "下次确认预览：$preview",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AccountTagBlockEmptyCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "当前没有可选的屏蔽标签",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AccountTagBlockErrorCard(
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            TextButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun AccountBlockedTagsLoading() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(32.dp))
        Text(
            text = "正在加载账号屏蔽标签…",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AccountBlockedTagsError(
    message: String,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(42.dp),
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        FilledTonalButton(onClick = onRetry) {
            Icon(
                Icons.Rounded.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("重试")
        }
    }
}

@Composable
private fun AccountBlockedTagsUnsupported(onOpenSettings: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            modifier = Modifier.size(76.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            text = "当前数据源不支持账号屏蔽标签",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "仅「内置 API」与「混合」模式可使用 JM 账号级屏蔽标签，请切换到对应数据源后重试。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        FilledTonalButton(onClick = onOpenSettings) {
            Text("前往本地设置")
        }
    }
}
