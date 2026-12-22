package com.par9uet.jm.ui.screens.readScreen

/** 阅读页请求定位到某个章节的某一页（滚动恢复、滑块、音量键共用）。 */
data class ReaderSeekRequest(
    val id: Int,
    val chapterId: Int,
    val pageIndex: Int,
    val animate: Boolean = true,
)

/** 参与章节拼接的章节视图信息。 */
data class StitchedChapterInfo(
    val chapterId: Int,
    val chapterName: String,
    val pageCount: Int,
)

/** 有缝 / 无缝衔接滚动列表中的一项：漫画页或章节分割条。 */
sealed interface StitchedEntry {
    val key: String
    val chapterId: Int

    data class Page(
        override val chapterId: Int,
        val chapterName: String,
        val pageIndex: Int,
        val isChapterFirst: Boolean,
        val isChapterLast: Boolean,
    ) : StitchedEntry {
        override val key: String get() = "page:" + chapterId + ":" + pageIndex
    }

    data class Divider(
        override val chapterId: Int,
        val chapterName: String,
        val previousChapterName: String,
    ) : StitchedEntry {
        override val key: String get() = "divider:" + chapterId
    }
}

/** 翻页模式跨章节滑动时的提交判定。 */
object ChapterSeamSwipeMath {
    const val COMMIT_RATIO = 0.25f

    fun commitThreshold(width: Float): Float =
        if (width.isFinite() && width > 0f) width * COMMIT_RATIO else 0f

    fun shouldCommit(offsetPx: Float, width: Float): Boolean {
        if (!offsetPx.isFinite() || !width.isFinite() || width <= 0f) return false
        return offsetPx >= commitThreshold(width)
    }
}

/**
 * 按章节顺序拼接页面。showDividers 为 true 时在章节衔接处插入分割条，
 * 首个章节前不插入。
 */
fun buildStitchedEntries(
    chapters: List<StitchedChapterInfo>,
    showDividers: Boolean,
): List<StitchedEntry> {
    val entries = ArrayList<StitchedEntry>(chapters.sumOf { it.pageCount } + chapters.size)
    chapters.forEachIndexed { index, chapter ->
        if (showDividers && index > 0) {
            entries += StitchedEntry.Divider(
                chapterId = chapter.chapterId,
                chapterName = chapter.chapterName,
                previousChapterName = chapters[index - 1].chapterName,
            )
        }
        for (pageIndex in 0 until chapter.pageCount) {
            entries += StitchedEntry.Page(
                chapterId = chapter.chapterId,
                chapterName = chapter.chapterName,
                pageIndex = pageIndex,
                isChapterFirst = pageIndex == 0,
                isChapterLast = pageIndex == chapter.pageCount - 1,
            )
        }
    }
    return entries
}

fun List<StitchedEntry>.indexOfPage(chapterId: Int, pageIndex: Int): Int =
    indexOfFirst { entry ->
        entry is StitchedEntry.Page && entry.chapterId == chapterId && entry.pageIndex == pageIndex
    }

fun List<StitchedEntry>.firstPageIndexOfChapter(chapterId: Int): Int =
    indexOfFirst { entry ->
        entry is StitchedEntry.Page && entry.chapterId == chapterId && entry.isChapterFirst
    }

fun List<StitchedEntry>.lastPageIndexOfChapter(chapterId: Int): Int =
    indexOfLast { entry ->
        entry is StitchedEntry.Page && entry.chapterId == chapterId && entry.isChapterLast
    }

/** 返回该列表项对应的页面信息；分割条返回 null，由调用方保持当前章节不变。 */
fun List<StitchedEntry>.pageEntryAt(index: Int): StitchedEntry.Page? =
    getOrNull(index) as? StitchedEntry.Page
