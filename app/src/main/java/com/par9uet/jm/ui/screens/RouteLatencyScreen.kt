package com.par9uet.jm.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.par9uet.jm.data.models.COMIC_API_SOURCE_BUILTIN
import com.par9uet.jm.data.models.COMIC_API_SOURCE_MIXED
import com.par9uet.jm.data.models.COMIC_API_SOURCE_NETWORK
import com.par9uet.jm.network.DohManager
import com.par9uet.jm.network.RouteGroup
import com.par9uet.jm.network.RouteLatencyTier
import com.par9uet.jm.network.RouteProbeResult
import com.par9uet.jm.network.classifyLatencyTier
import com.par9uet.jm.network.formatRouteProbeBadge
import com.par9uet.jm.network.routeProbeKey
import com.par9uet.jm.store.LocalSettingManager
import com.par9uet.jm.ui.components.CommonScaffold
import com.par9uet.jm.ui.viewModel.RouteLatencyViewModel
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.getKoin

@Composable
fun RouteLatencyScreen(
    viewModel: RouteLatencyViewModel = koinViewModel(),
    localSettingManager: LocalSettingManager = getKoin().get(),
    dohManager: DohManager = getKoin().get(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val localSetting by localSettingManager.localSettingState.collectAsState()
    val dohStatus by dohManager.status.collectAsState()
    val mainNavController = LocalMainNavController.current

    val sourceLabel = when (localSetting.comicApiSource) {
        COMIC_API_SOURCE_BUILTIN -> "内置 API"
        COMIC_API_SOURCE_MIXED -> "混合 API"
        COMIC_API_SOURCE_NETWORK -> "网络 API"
        else -> localSetting.comicApiSource
    }

    val hasReachableEmbedded = uiState.embeddedDomains.any { domain ->
        uiState.results[routeProbeKey(RouteGroup.EMBEDDED_API, domain)]?.isReachable == true
    }

    CommonScaffold(title = "线路延迟检测") {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                modifier = Modifier.size(40.dp),
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = null,
                                    modifier = Modifier.padding(9.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "当前数据源：$sourceLabel",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = if (uiState.preferredEmbeddedDomain.isNotBlank()) {
                                        "内置优先线路：${uiState.preferredEmbeddedDomain}"
                                    } else {
                                        "等待检测并选择可用线路"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = if (dohStatus.active) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { mainNavController.navigate("dohSetting") },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Dns,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (dohStatus.active) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                                Text(
                                    text = if (dohStatus.active) {
                                        "DoH 已启用（${dohStatus.serverName}）· 测速结果走 DoH 解析"
                                    } else {
                                        "DoH 未启用 · 若直连 DNS 异常可点击前往开启 DoH"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (dohStatus.active) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FilledTonalButton(
                                modifier = Modifier.weight(1f),
                                enabled = !uiState.isTestingAll,
                                onClick = { viewModel.testAll() },
                            ) {
                                if (uiState.isTestingAll) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("检测中...")
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Speed,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("检测全部")
                                }
                            }
                            OutlinedButton(
                                modifier = Modifier.weight(1f),
                                enabled = !uiState.isRefreshingDomains,
                                onClick = { viewModel.refreshEmbeddedDomains() },
                            ) {
                                if (uiState.isRefreshingDomains) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("更新中...")
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudSync,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("刷新域名")
                                }
                            }
                        }
                    }
                }
            }

            // 分组 1：内置 API 线路
            item {
                RouteSectionHeader(
                    title = "内置 API 线路",
                    subtitle = "校验 /setting 接口真实可用性，点击条目可设为优先线路",
                    testing = RouteGroup.EMBEDDED_API in uiState.testingGroups,
                    onTestGroup = { viewModel.testGroup(RouteGroup.EMBEDDED_API) },
                    extraActionLabel = if (hasReachableEmbedded) "选用最快" else null,
                    onExtraAction = { viewModel.selectFastestEmbeddedDomain() },
                )
            }
            if (uiState.embeddedDomains.isEmpty()) {
                item {
                    EmptyRouteNotice("暂未获取到内置 API 线路，可点击上方「刷新域名」重试。")
                }
            } else {
                items(uiState.embeddedDomains, key = { "embedded_$it" }) { domain ->
                    RouteLatencyRow(
                        title = domain,
                        subtitle = if (domain == uiState.preferredEmbeddedDomain) "当前优先使用" else "点击设为优先线路",
                        icon = Icons.Rounded.Api,
                        selected = domain == uiState.preferredEmbeddedDomain,
                        result = uiState.results[routeProbeKey(RouteGroup.EMBEDDED_API, domain)],
                        onSelect = { viewModel.selectEmbeddedDomain(domain) },
                        onTest = { viewModel.testSingle(RouteGroup.EMBEDDED_API, domain) },
                    )
                }
            }

            // 分组 2：图片 CDN 线路
            item {
                RouteSectionHeader(
                    title = "图片 CDN 线路",
                    subtitle = "封面与章节图片下载节点连通性延迟（自动按节点兜底切换）",
                    testing = RouteGroup.IMAGE_CDN in uiState.testingGroups,
                    onTestGroup = { viewModel.testGroup(RouteGroup.IMAGE_CDN) },
                )
            }
            items(uiState.imageCdnHosts, key = { "cdn_$it" }) { host ->
                RouteLatencyRow(
                    title = host,
                    subtitle = "图片加速节点",
                    icon = Icons.Rounded.Image,
                    selected = false,
                    result = uiState.results[routeProbeKey(RouteGroup.IMAGE_CDN, host)],
                    onSelect = null,
                    onTest = { viewModel.testSingle(RouteGroup.IMAGE_CDN, host) },
                )
            }

            // 分组 3：网络 API 线路
            item {
                RouteSectionHeader(
                    title = "网络 API 线路",
                    subtitle = "用于网络 API / 混合模式，点击条目可切换默认网络 API",
                    testing = RouteGroup.NETWORK_API in uiState.testingGroups,
                    onTestGroup = { viewModel.testGroup(RouteGroup.NETWORK_API) },
                )
            }
            items(uiState.networkApiList, key = { "network_$it" }) { url ->
                RouteLatencyRow(
                    title = url.removePrefix("https://").removePrefix("http://"),
                    subtitle = if (url == uiState.selectedNetworkApi) "当前已选中" else url,
                    icon = Icons.Rounded.Public,
                    selected = url == uiState.selectedNetworkApi,
                    result = uiState.results[routeProbeKey(RouteGroup.NETWORK_API, url)],
                    onSelect = { viewModel.selectNetworkApi(url) },
                    onTest = { viewModel.testSingle(RouteGroup.NETWORK_API, url) },
                )
            }
        }
    }
}

@Composable
private fun RouteSectionHeader(
    title: String,
    subtitle: String,
    testing: Boolean,
    onTestGroup: () -> Unit,
    extraActionLabel: String? = null,
    onExtraAction: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (extraActionLabel != null && onExtraAction != null) {
                TextButton(onClick = onExtraAction) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(extraActionLabel)
                }
            }
            TextButton(
                enabled = !testing,
                onClick = onTestGroup,
            ) {
                if (testing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text("测本组")
                }
            }
        }
    }
}

@Composable
private fun EmptyRouteNotice(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RouteLatencyRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    result: RouteProbeResult?,
    onSelect: (() -> Unit)?,
    onTest: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onSelect != null) Modifier.clickable(onClick = onSelect) else Modifier),
        shape = MaterialTheme.shapes.extraLarge,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = MaterialTheme.shapes.large,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                contentColor = if (selected) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            ) {
                Icon(
                    imageVector = if (selected) Icons.Rounded.Check else icon,
                    contentDescription = if (selected) "当前线路" else null,
                    modifier = Modifier.padding(9.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (result != null) {
                    RouteLatencyBadge(result = result)
                }
            }
            IconButton(
                enabled = result?.isTesting != true,
                onClick = onTest,
            ) {
                if (result?.isTesting == true) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "检测 $title 延迟",
                    )
                }
            }
        }
    }
}

@Composable
private fun RouteLatencyBadge(result: RouteProbeResult) {
    val tier = classifyLatencyTier(result)
    val colorScheme = MaterialTheme.colorScheme
    val (containerColor, contentColor) = when {
        result.isTesting -> colorScheme.surfaceContainerHighest to colorScheme.onSurfaceVariant
        tier == RouteLatencyTier.FAST -> colorScheme.tertiaryContainer to colorScheme.onTertiaryContainer
        tier == RouteLatencyTier.NORMAL -> colorScheme.secondaryContainer to colorScheme.onSecondaryContainer
        tier == RouteLatencyTier.SLOW -> colorScheme.surfaceContainerHighest to colorScheme.onSurface
        else -> colorScheme.errorContainer to colorScheme.onErrorContainer
    }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = containerColor,
    ) {
        Text(
            text = formatRouteProbeBadge(result),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
