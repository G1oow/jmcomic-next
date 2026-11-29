package com.par9uet.jm.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.par9uet.jm.ui.theme.LocalAppMotion
import com.par9uet.jm.ui.theme.motionEasing

enum class ToastTone {
    Success,
    Error,
    Warning,
    Info,
}

private val errorKeywords = listOf(
    "失败",
    "错误",
    "异常",
    "不可用",
    "无效",
    "超时",
    "内存不足",
    "无法",
    "未找到",
    "不存在",
)

private val warningKeywords = listOf(
    "警告",
    "未选择",
    "未检测到",
    "为空",
    "已取消",
    "已在",
    "最后一页",
    "没有可",
    "请至少",
    "仅补齐",
    "未保存",
    "自动取消",
)

private val successKeywords = listOf(
    "成功",
    "已保存",
    "已复制",
    "已添加",
    "已删除",
    "已清空",
    "已恢复",
    "已创建",
    "已重新",
    "已收藏",
    "已切换",
    "完整",
    "测速完成",
)

/**
 * 根据提示文案推断视觉语义，统一区分成功、错误、提醒与普通信息。
 * 错误优先级高于成功（例如“已收藏但移动到收藏夹失败”应按错误/异常展示）。
 */
internal fun classifyToastTone(message: String): ToastTone {
    val text = message.trim()
    if (text.isEmpty()) return ToastTone.Info
    if (errorKeywords.any { text.contains(it, ignoreCase = true) }) return ToastTone.Error
    if (warningKeywords.any { text.contains(it, ignoreCase = true) }) return ToastTone.Warning
    if (successKeywords.any { text.contains(it, ignoreCase = true) }) return ToastTone.Success
    return ToastTone.Info
}

private data class ToastPalette(
    val containerColor: Color,
    val contentColor: Color,
    val badgeContainerColor: Color,
    val badgeContentColor: Color,
    val borderColor: Color,
    val icon: ImageVector,
)

@Composable
fun AppToastHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(
        hostState = hostState,
        modifier = modifier,
    ) { snackbarData ->
        AppToastBanner(snackbarData = snackbarData)
    }
}

@Composable
private fun AppToastBanner(
    snackbarData: SnackbarData,
) {
    val motion = LocalAppMotion.current
    val tone = remember(snackbarData.visuals.message) {
        classifyToastTone(snackbarData.visuals.message)
    }
    val colorScheme = MaterialTheme.colorScheme
    val palette = when (tone) {
        ToastTone.Error -> ToastPalette(
            containerColor = colorScheme.errorContainer,
            contentColor = colorScheme.onErrorContainer,
            badgeContainerColor = colorScheme.error,
            badgeContentColor = colorScheme.onError,
            borderColor = colorScheme.error.copy(alpha = 0.28f),
            icon = Icons.Rounded.ErrorOutline,
        )
        ToastTone.Success -> ToastPalette(
            containerColor = colorScheme.primaryContainer,
            contentColor = colorScheme.onPrimaryContainer,
            badgeContainerColor = colorScheme.primary,
            badgeContentColor = colorScheme.onPrimary,
            borderColor = colorScheme.primary.copy(alpha = 0.24f),
            icon = Icons.Rounded.Check,
        )
        ToastTone.Warning -> ToastPalette(
            containerColor = colorScheme.tertiaryContainer,
            contentColor = colorScheme.onTertiaryContainer,
            badgeContainerColor = colorScheme.tertiary,
            badgeContentColor = colorScheme.onTertiary,
            borderColor = colorScheme.tertiary.copy(alpha = 0.24f),
            icon = Icons.Rounded.WarningAmber,
        )
        ToastTone.Info -> ToastPalette(
            containerColor = colorScheme.surfaceContainerHighest,
            contentColor = colorScheme.onSurface,
            badgeContainerColor = colorScheme.secondaryContainer,
            badgeContentColor = colorScheme.onSecondaryContainer,
            borderColor = colorScheme.outlineVariant.copy(alpha = 0.65f),
            icon = Icons.Rounded.Info,
        )
    }

    val enterProgress = remember(snackbarData) {
        Animatable(if (motion.enabled) 0f else 1f)
    }
    LaunchedEffect(snackbarData, motion.enabled) {
        if (motion.enabled) {
            enterProgress.snapTo(0f)
            enterProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = motion.enterMs.coerceAtMost(240),
                    easing = motionEasing,
                ),
            )
        } else {
            enterProgress.snapTo(1f)
        }
    }

    val progress = enterProgress.value
    Box(
        modifier = Modifier
            .padding(horizontal = 20.dp)
            .graphicsLayer {
                alpha = progress
                translationY = (1f - progress) * 18f
                val scale = 0.96f + 0.04f * progress
                scaleX = scale
                scaleY = scale
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(min = 132.dp, max = 380.dp)
                .clickable(onClick = { snackbarData.dismiss() }),
            shape = MaterialTheme.shapes.large,
            color = palette.containerColor,
            contentColor = palette.contentColor,
            border = BorderStroke(1.dp, palette.borderColor),
            tonalElevation = 4.dp,
            shadowElevation = 6.dp,
        ) {
            Row(
                modifier = Modifier.padding(
                    start = 12.dp,
                    end = if (snackbarData.visuals.withDismissAction) 6.dp else 16.dp,
                    top = 10.dp,
                    bottom = 10.dp,
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    modifier = Modifier.size(26.dp),
                    shape = CircleShape,
                    color = palette.badgeContainerColor,
                    contentColor = palette.badgeContentColor,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = palette.icon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Text(
                    text = snackbarData.visuals.message,
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = palette.contentColor,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                snackbarData.visuals.actionLabel?.let { actionLabel ->
                    TextButton(
                        onClick = { snackbarData.performAction() },
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.badgeContainerColor,
                        )
                    }
                }
                if (snackbarData.visuals.withDismissAction) {
                    IconButton(
                        onClick = { snackbarData.dismiss() },
                        modifier = Modifier.size(28.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭提示",
                            modifier = Modifier.size(16.dp),
                            tint = palette.contentColor.copy(alpha = 0.72f),
                        )
                    }
                }
            }
        }
    }
}
