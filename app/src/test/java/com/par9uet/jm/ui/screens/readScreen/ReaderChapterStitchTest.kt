package com.par9uet.jm.ui.screens.readScreen

import com.par9uet.jm.data.models.CHAPTER_TRANSITION_ELASTIC
import com.par9uet.jm.data.models.CHAPTER_TRANSITION_OFF
import com.par9uet.jm.data.models.CHAPTER_TRANSITION_SEAMED
import com.par9uet.jm.data.models.CHAPTER_TRANSITION_SEAMLESS
import com.par9uet.jm.data.models.normalizeChapterTransitionMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderChapterStitchTest {
    private val chapters = listOf(
        StitchedChapterInfo(chapterId = 10, chapterName = "第一话", pageCount = 2),
        StitchedChapterInfo(chapterId = 20, chapterName = "第二话", pageCount = 1),
    )

    @Test
    fun seamlessBuildsContinuousPagesWithoutDivider() {
        val entries = buildStitchedEntries(chapters, showDividers = false)
        assertEquals(3, entries.size)
        assertTrue(entries.all { it is StitchedEntry.Page })
        val pages = entries.map { it as StitchedEntry.Page }
        assertEquals(listOf(10, 10, 20), pages.map { it.chapterId })
        assertEquals(listOf(0, 1, 0), pages.map { it.pageIndex })
        assertEquals(listOf(true, false, true), pages.map { it.isChapterFirst })
        assertEquals(listOf(false, true, true), pages.map { it.isChapterLast })
    }

    @Test
    fun seamedInsertsDividerOnlyBeforeLaterChapters() {
        val entries = buildStitchedEntries(chapters, showDividers = true)
        assertEquals(4, entries.size)
        assertTrue(entries[0] is StitchedEntry.Page)
        assertTrue(entries[1] is StitchedEntry.Page)
        val divider = entries[2] as StitchedEntry.Divider
        assertEquals(20, divider.chapterId)
        assertEquals("第二话", divider.chapterName)
        assertEquals("第一话", divider.previousChapterName)
        assertEquals("divider:20", divider.key)
        assertTrue(entries[3] is StitchedEntry.Page)
        assertEquals(entries.size, entries.map { it.key }.toSet().size)
    }

    @Test
    fun lookupHelpersLocateChapterPageBoundaries() {
        val entries = buildStitchedEntries(chapters, showDividers = true)
        assertEquals(0, entries.indexOfPage(10, 0))
        assertEquals(1, entries.indexOfPage(10, 1))
        assertEquals(3, entries.indexOfPage(20, 0))
        assertEquals(-1, entries.indexOfPage(20, 1))
        assertEquals(0, entries.firstPageIndexOfChapter(10))
        assertEquals(1, entries.lastPageIndexOfChapter(10))
        assertEquals(3, entries.firstPageIndexOfChapter(20))
        assertEquals(3, entries.lastPageIndexOfChapter(20))
        assertNull(entries.pageEntryAt(2))
        assertNotNull(entries.pageEntryAt(3))
    }

    @Test
    fun swipeCommitRequiresQuarterOfViewport() {
        assertEquals(250f, ChapterSeamSwipeMath.commitThreshold(1000f), 0.001f)
        assertFalse(ChapterSeamSwipeMath.shouldCommit(249f, 1000f))
        assertTrue(ChapterSeamSwipeMath.shouldCommit(250f, 1000f))
        assertTrue(ChapterSeamSwipeMath.shouldCommit(1000f, 1000f))
        assertFalse(ChapterSeamSwipeMath.shouldCommit(500f, 0f))
        assertFalse(ChapterSeamSwipeMath.shouldCommit(Float.NaN, 1000f))
    }

    @Test
    fun transitionModeNormalizesUnknownValuesToElastic() {
        assertEquals(CHAPTER_TRANSITION_OFF, normalizeChapterTransitionMode("off"))
        assertEquals(CHAPTER_TRANSITION_SEAMED, normalizeChapterTransitionMode("seamed"))
        assertEquals(CHAPTER_TRANSITION_SEAMLESS, normalizeChapterTransitionMode("seamless"))
        assertEquals(CHAPTER_TRANSITION_ELASTIC, normalizeChapterTransitionMode(null))
        assertEquals(CHAPTER_TRANSITION_ELASTIC, normalizeChapterTransitionMode("unknown"))
    }
}
