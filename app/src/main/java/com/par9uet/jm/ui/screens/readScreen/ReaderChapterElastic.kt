package com.par9uet.jm.ui.screens.readScreen

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import com.par9uet.jm.ui.theme.LocalAppMotion
import com.par9uet.jm.ui.theme.motionEasing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/** 章节边界弹性拖拽的方向轴：滚动阅读为纵向，翻页阅读为横向。 */
enum class ChapterElasticAxis { Vertical, Horizontal }

/**
 * 「弹性确认」的纯数值换算：越界拖拽累积的位移经由阻尼映射为可见位移，
 * 达到视口一定比例后松手才真正切换章节。改成常量即可调整手感，也便于单测。
 */
internal object ChapterElasticMath {
    // 视觉位移相对手指位移的阻尼比例
    const val DAMPING = 0.5f
    // 触发切章所需的越界拖拽距离占视口轴长的比例
    const val TRIGGER_RATIO = 0.2f

    fun triggerThreshold(axisLength: Float): Float =
        if (axisLength.isFinite() && axisLength > 0f) axisLength * TRIGGER_RATIO else 0f

    fun visualOffset(raw: Float, axisLength: Float): Float {
        if (!raw.isFinite()) return 0f
        val limit = triggerThreshold(axisLength) * 2f
        if (limit <= 0f) return 0f
        return (raw * DAMPING).coerceIn(-limit, limit)
    }

    fun isTriggered(raw: Float, axisLength: Float): Boolean {
        val threshold = triggerThreshold(axisLength)
        return threshold > 0f && abs(raw) >= threshold
    }

    // 提示条进度：0 为刚越过边界，1 为已达触发阈值
    fun visualProgress(offset: Float, axisLength: Float): Float {
        val visualThreshold = triggerThreshold(axisLength) * DAMPING
        if (visualThreshold <= 0f || !offset.isFinite()) return 0f
        return (abs(offset) / visualThreshold).coerceIn(0f, 1f)
    }
}

/**
 * 一次连续拖拽越过章节边界后的累积位移。forward 为正：滚动模式是向上拖，翻页模式是向左拖。
 * 仅在已处于边界且继续朝边界外拖动时接管手势，拖回原点立即交还控制权，因此列表/翻页本身的行为不变。
 */
internal class ChapterElasticDragTracker {
    var raw: Float = 0f
        private set

    /** 返回 true 表示该次移动由弹性手势接管，调用方应消费事件。 */
    fun onDrag(forwardDelta: Float, atStart: Boolean, atEnd: Boolean): Boolean {
        if (!forwardDelta.isFinite()) return raw != 0f
        if (raw == 0f) {
            val pullingForward = forwardDelta > 0f && atEnd
            val pullingBackward = forwardDelta < 0f && atStart
            if (!pullingForward && !pullingBackward) return false
        }
        val next = raw + forwardDelta
        val crossedOrigin = raw > 0f && next <= 0f || raw < 0f && next >= 0f
        if (crossedOrigin) {
            raw = 0f
            return false
        }
        raw = next
        return true
    }

    fun reset() {
        raw = 0f
    }
}

@Stable
class ChapterElasticState internal constructor(private val scope: CoroutineScope) {
    /** 施加在内容上的可见位移（像素，正值为朝下一章方向）。 */
    var offset by mutableFloatStateOf(0f)
        private set

    /** 视口沿拖拽轴的长度（像素），用于换算阈值与进度。 */
    var axisLength by mutableFloatStateOf(0f)
        private set

    /** 1 = 前往下一章，-1 = 前往上一章，0 = 无方向。 */
    var direction by mutableIntStateOf(0)
        private set

    internal var raw by mutableFloatStateOf(0f)
        private set

    private var settleJob: Job? = null

    internal fun drag(rawValue: Float, axisLength: Float) {
        settleJob?.cancel()
        settleJob = null
        raw = rawValue
        this.axisLength = axisLength
        offset = ChapterElasticMath.visualOffset(rawValue, axisLength)
        direction = when {
            rawValue > 0f -> 1
            rawValue < 0f -> -1
            else -> 0
        }
    }

    internal fun settle(durationMs: Int) {
        val start = offset
        raw = 0f
        settleJob?.cancel()
        if (durationMs <= 0 || start == 0f) {
            offset = 0f
            direction = 0
            return
        }
        settleJob = scope.launch {
            animate(
                initialValue = start,
                targetValue = 0f,
                animationSpec = tween(durationMillis = durationMs, easing = motionEasing)
            ) { value, _ ->
                offset = value
            }
            direction = 0
        }
    }

    internal fun cancel() {
        raw = 0f
        offset = 0f
        direction = 0
        settleJob?.cancel()
        settleJob = null
    }
}

@Composable
fun rememberChapterElasticState(): ChapterElasticState {
    val scope = rememberCoroutineScope()
    return remember(scope) { ChapterElasticState(scope) }
}

/**
 * 在章节首尾接管越界拖拽：位移经由阻尼呈现，松手时越过阈值才触发 [onTrigger]，
 * 拖回原点则取消，不改变列表/翻页在章节内部的原有滚动手感。
 */
@Composable
fun Modifier.chapterElasticDrag(
    state: ChapterElasticState,
    enabled: Boolean,
    axis: ChapterElasticAxis,
    atStart: () -> Boolean,
    atEnd: () -> Boolean,
    onPullStart: () -> Unit = {},
    onTrigger: (forward: Boolean) -> Unit,
): Modifier {
    if (!enabled) return this
    val settleMs = LocalAppMotion.current.pageTurnMs
    val currentAtStart by rememberUpdatedState(atStart)
    val currentAtEnd by rememberUpdatedState(atEnd)
    val currentOnPullStart by rememberUpdatedState(onPullStart)
    val currentOnTrigger by rememberUpdatedState(onTrigger)
    return this.pointerInput(state, axis) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val tracker = ChapterElasticDragTracker()
            val axisLength = (if (axis == ChapterElasticAxis.Vertical) size.height else size.width).toFloat()
            var pullNotified = false
            var handledRelease = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    // 多指手势属于缩放，交还给缩放处理
                    if (event.changes.count { it.pressed } > 1) {
                        if (tracker.raw != 0f) {
                            tracker.reset()
                            state.settle(settleMs)
                            handledRelease = true
                        }
                        break
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        val raw = tracker.raw
                        if (raw != 0f) {
                            change.consume()
                            val triggered = ChapterElasticMath.isTriggered(raw, axisLength)
                            tracker.reset()
                            handledRelease = true
                            state.settle(settleMs)
                            if (triggered) {
                                currentOnTrigger(raw > 0f)
                            }
                        }
                        break
                    }
                    val delta = change.positionChange()
                    val forwardDelta = if (axis == ChapterElasticAxis.Vertical) -delta.y else -delta.x
                    val consuming = tracker.onDrag(forwardDelta, currentAtStart(), currentAtEnd())
                    if (consuming) {
                        change.consume()
                        if (!pullNotified) {
                            pullNotified = true
                            currentOnPullStart()
                        }
                    }
                    state.drag(tracker.raw, axisLength)
                }
            } finally {
                // 手势被打断（重组、进入缩放等）时不能留下位移
                if (!handledRelease && state.raw != 0f) {
                    state.cancel()
                }
            }
        }
    }
}

/** 越界拖拽期间的提示条，随进度淡入并提示松手切章。 */
@Composable
fun ChapterElasticHint(
    state: ChapterElasticState,
    modifier: Modifier = Modifier,
) {
    val ready by remember(state) {
        derivedStateOf {
            ChapterElasticMath.visualProgress(state.offset, state.axisLength) >= 1f
        }
    }
    val direction = state.direction
    if (direction == 0) return
    val text = when {
        direction > 0 && ready -> "松开前往下一章"
        direction > 0 -> "继续拖动前往下一章"
        ready -> "松开前往上一章"
        else -> "继续拖动前往上一章"
    }
    Surface(
        modifier = modifier.graphicsLayer {
            val progress = ChapterElasticMath.visualProgress(state.offset, state.axisLength)
            alpha = progress
            val scale = 0.9f + 0.1f * progress
            scaleX = scale
            scaleY = scale
        },
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        tonalElevation = 3.dp,
        shadowElevation = 3.dp,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
