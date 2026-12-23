package com.par9uet.jm.data.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TagBlockTest {

    @Test
    fun allowsEditingWhenEditableUnlockedLevelOkAndLevelAtLeastEight() {
        val state = TagBlockState(
            editable = true,
            unlocked = true,
            level = 8,
            levelOk = true,
        )

        assertTrue(state.canEdit)
    }

    @Test
    fun rejectsEditingWhenLevelBelowEight() {
        val state = TagBlockState(
            editable = true,
            unlocked = true,
            level = 7,
            levelOk = true,
        )

        assertFalse(state.canEdit)
    }

    @Test
    fun rejectsEditingWhenNotEditable() {
        val state = TagBlockState(
            editable = false,
            unlocked = true,
            level = 12,
            levelOk = true,
        )

        assertFalse(state.canEdit)
    }

    @Test
    fun rejectsEditingWhenLocked() {
        val state = TagBlockState(
            editable = true,
            unlocked = false,
            level = 12,
            levelOk = true,
        )

        assertFalse(state.canEdit)
    }

    @Test
    fun rejectsEditingWhenLevelNotOk() {
        val state = TagBlockState(
            editable = true,
            unlocked = true,
            level = 12,
            levelOk = false,
        )

        assertFalse(state.canEdit)
    }

    @Test
    fun togglesTagSelection() {
        assertEquals(listOf("NTR"), toggleTagSelection(emptyList(), "NTR"))
        assertEquals(listOf("NTR", "猎奇"), toggleTagSelection(listOf("NTR"), "猎奇"))
        assertEquals(listOf("猎奇"), toggleTagSelection(listOf("NTR", "猎奇"), "NTR"))
    }

    @Test
    fun buildsInitialSelectionFromSavedTags() {
        val state = TagBlockState(
            savedTags = listOf("NTR", " ", "NTR", "猎奇"),
        )

        assertEquals(listOf("NTR", "猎奇"), initialTagBlockSelection(state))
    }

    @Test
    fun mergesSavedTagsMissingFromServerOptions() {
        val options = mergeTagBlockOptions(
            tagList = listOf(
                TagBlockItem("纯爱", false),
                TagBlockItem("NTR", true),
            ),
            savedTags = listOf("NTR", "旧标签", "旧标签"),
        )

        assertEquals(
            listOf(
                TagBlockItem("纯爱", false),
                TagBlockItem("NTR", true),
                TagBlockItem("旧标签", true),
            ),
            options,
        )
    }

    @Test
    fun mergesTagsWhileIgnoringBlankAndDuplicateSavedTags() {
        val options = mergeTagBlockOptions(
            tagList = listOf(TagBlockItem("纯爱", false)),
            savedTags = listOf(" ", "旧标签", "旧标签", ""),
        )

        assertEquals(
            listOf(
                TagBlockItem("纯爱", false),
                TagBlockItem("旧标签", true),
            ),
            options,
        )
    }
}
