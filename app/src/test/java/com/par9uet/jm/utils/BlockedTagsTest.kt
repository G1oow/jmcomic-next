package com.par9uet.jm.utils

import com.par9uet.jm.data.models.Comic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlockedTagsTest {
    @Test
    fun mergesLegacyTemplatesAndHomeExclusionsIntoOneList() {
        val raw = """
            {
              "blockedTagList": ["A", "b"],
              "homeExcludedTags": ["B", "c"],
              "blockedTagTemplateList": [
                {"name": "避雷", "tagList": ["d", "A"]},
                {"name": "空模板", "tagList": []}
              ]
            }
        """.trimIndent()

        assertEquals(listOf("A", "b", "c", "d"), parseLegacyBlockedTags(raw))
    }

    @Test
    fun toleratesMissingOrBrokenLegacySettings() {
        assertEquals(emptyList<String>(), parseLegacyBlockedTags(null))
        assertEquals(emptyList<String>(), parseLegacyBlockedTags(""))
        assertEquals(emptyList<String>(), parseLegacyBlockedTags("not json"))
        assertEquals(emptyList<String>(), parseLegacyBlockedTags("{}"))
        assertEquals(
            listOf("solo"),
            parseLegacyBlockedTags("""{"blockedTagList":["solo"],"homeExcludedTags":"unexpected"}""")
        )
    }

    @Test
    fun matchesTagRoleAndWorkIgnoringCaseAndBlanks() {
        val comic = Comic.create(id = 1, name = "comic", authorList = listOf("author")).copy(
            tagList = listOf("NTR"),
            roleList = listOf("角色 A"),
            workList = listOf("作品 A"),
        )

        assertTrue(comic.isBlockedByTags(listOf("ntr")))
        assertTrue(comic.isBlockedByTags(listOf("  角色 a  ")))
        assertTrue(comic.isBlockedByTags(listOf("作品 a")))
        assertFalse(comic.isBlockedByTags(listOf("其他")))
        assertFalse(comic.isBlockedByTags(emptyList()))
    }

    @Test
    fun removesEveryComicThatHitsABlockedTag() {
        val blocked = Comic.create(id = 1, name = "blocked", authorList = listOf("author"))
            .copy(tagList = listOf("ntr"))
        val allowed = Comic.create(id = 2, name = "allowed", authorList = listOf("author"))

        assertEquals(listOf(allowed), listOf(blocked, allowed).filterBlockedTags(listOf("NTR")))
        assertEquals(
            listOf(blocked, allowed),
            listOf(blocked, allowed).filterBlockedTags(emptyList())
        )
    }
}