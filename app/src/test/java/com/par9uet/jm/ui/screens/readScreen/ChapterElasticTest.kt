package com.par9uet.jm.ui.screens.readScreen

import com.par9uet.jm.data.models.CHAPTER_TRANSITION_ELASTIC
import com.par9uet.jm.data.models.LocalSetting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterElasticTest {
    @Test
    fun elasticConfirmIsEnabledByDefault() {
        assertEquals(CHAPTER_TRANSITION_ELASTIC, LocalSetting().chapterTransitionMode)
    }

    @Test
    fun thresholdIsProportionalToViewportAxis() {
        assertEquals(200f, ChapterElasticMath.triggerThreshold(1000f), 0.001f)
        assertEquals(0f, ChapterElasticMath.triggerThreshold(0f), 0.001f)
        assertEquals(0f, ChapterElasticMath.triggerThreshold(Float.NaN), 0.001f)
    }

    @Test
    fun visualOffsetIsDampedAndClamped() {
        assertEquals(25f, ChapterElasticMath.visualOffset(50f, 1000f), 0.001f)
        assertEquals(-25f, ChapterElasticMath.visualOffset(-50f, 1000f), 0.001f)
        // 阻尼上限为触发阈值的两倍，防止无限拉长
        assertEquals(400f, ChapterElasticMath.visualOffset(5000f, 1000f), 0.001f)
        assertEquals(-400f, ChapterElasticMath.visualOffset(-5000f, 1000f), 0.001f)
        assertEquals(0f, ChapterElasticMath.visualOffset(120f, 0f), 0.001f)
        assertEquals(0f, ChapterElasticMath.visualOffset(Float.NaN, 1000f), 0.001f)
    }

    @Test
    fun triggerNeedsFullThresholdInEitherDirection() {
        assertFalse(ChapterElasticMath.isTriggered(199f, 1000f))
        assertTrue(ChapterElasticMath.isTriggered(200f, 1000f))
        assertTrue(ChapterElasticMath.isTriggered(-200f, 1000f))
        assertFalse(ChapterElasticMath.isTriggered(-199f, 1000f))
        assertFalse(ChapterElasticMath.isTriggered(400f, 0f))
    }

    @Test
    fun visualProgressReachesOneAtThreshold() {
        assertEquals(0f, ChapterElasticMath.visualProgress(0f, 1000f), 0.001f)
        assertEquals(0.5f, ChapterElasticMath.visualProgress(50f, 1000f), 0.001f)
        assertEquals(1f, ChapterElasticMath.visualProgress(100f, 1000f), 0.001f)
        assertEquals(1f, ChapterElasticMath.visualProgress(-400f, 1000f), 0.001f)
        assertEquals(0f, ChapterElasticMath.visualProgress(50f, 0f), 0.001f)
    }

    @Test
    fun dragInsideChapterIsNotIntercepted() {
        val tracker = ChapterElasticDragTracker()
        assertFalse(tracker.onDrag(forwardDelta = 40f, atStart = false, atEnd = false))
        assertEquals(0f, tracker.raw, 0.001f)
        // 位于章末但朝章节内部拖动，仍交还给列表/翻页
        assertFalse(tracker.onDrag(forwardDelta = -40f, atStart = false, atEnd = true))
        assertEquals(0f, tracker.raw, 0.001f)
    }

    @Test
    fun pullingPastChapterEndConsumesUntilReleased() {
        val tracker = ChapterElasticDragTracker()
        assertTrue(tracker.onDrag(forwardDelta = 60f, atStart = false, atEnd = true))
        assertEquals(60f, tracker.raw, 0.001f)
        assertTrue(tracker.onDrag(forwardDelta = 40f, atStart = false, atEnd = true))
        assertEquals(100f, tracker.raw, 0.001f)
        assertTrue(ChapterElasticMath.isTriggered(tracker.raw, 500f))
    }

    @Test
    fun pullingPastChapterStartUsesNegativeDirection() {
        val tracker = ChapterElasticDragTracker()
        assertTrue(tracker.onDrag(forwardDelta = -60f, atStart = true, atEnd = false))
        assertEquals(-60f, tracker.raw, 0.001f)
        tracker.reset()
        assertEquals(0f, tracker.raw, 0.001f)
    }

    @Test
    fun draggingBackToOriginHandsControlBack() {
        val tracker = ChapterElasticDragTracker()
        assertTrue(tracker.onDrag(forwardDelta = 100f, atStart = false, atEnd = true))
        // 回拖未过原点时仍由弹性手势接管，位移逐步收敛
        assertTrue(tracker.onDrag(forwardDelta = -60f, atStart = false, atEnd = true))
        assertEquals(40f, tracker.raw, 0.001f)
        // 越过原点后立即交还事件，且不会反向累积
        assertFalse(tracker.onDrag(forwardDelta = -50f, atStart = false, atEnd = true))
        assertEquals(0f, tracker.raw, 0.001f)
        // 下一次仍从章末向前拖时可重新接管
        assertTrue(tracker.onDrag(forwardDelta = 30f, atStart = false, atEnd = true))
        assertEquals(30f, tracker.raw, 0.001f)
    }

    @Test
    fun nonFiniteDragDeltaDoesNotCreateOffset() {
        val tracker = ChapterElasticDragTracker()
        assertFalse(tracker.onDrag(Float.NaN, atStart = false, atEnd = true))
        assertEquals(0f, tracker.raw, 0.001f)
        assertTrue(tracker.onDrag(50f, atStart = false, atEnd = true))
        assertTrue(tracker.onDrag(Float.POSITIVE_INFINITY, atStart = false, atEnd = true))
        assertEquals(50f, tracker.raw, 0.001f)
    }
}
