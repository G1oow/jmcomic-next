package com.par9uet.jm.data.models

data class TagBlockItem(
    val tag: String,
    val blocked: Boolean = false,
)

data class TagBlockState(
    val editable: Boolean = false,
    val unlocked: Boolean = false,
    val level: Int = 0,
    val levelOk: Boolean = false,
    val lockReason: String = "",
    val lastConfirmAt: String = "",
    val nextEditableAt: String = "",
    val confirmNextPreview: String = "",
    val updatedAtDisplay: String = "",
    val savedTags: List<String> = emptyList(),
    val tagList: List<TagBlockItem> = emptyList(),
) {
    val canEdit: Boolean
        get() = editable && unlocked && levelOk && level >= MIN_EDIT_LEVEL

    companion object {
        const val MIN_EDIT_LEVEL = 8
    }
}

internal fun initialTagBlockSelection(state: TagBlockState): List<String> =
    state.savedTags.filter { it.isNotBlank() }.distinct()

internal fun toggleTagSelection(selection: List<String>, tag: String): List<String> =
    if (tag in selection) selection.filterNot { it == tag } else selection + tag

internal fun mergeTagBlockOptions(
    tagList: List<TagBlockItem>,
    savedTags: List<String>,
): List<TagBlockItem> {
    val knownTags = tagList.map { it.tag }.toSet()
    val savedOnly = savedTags
        .filter { it.isNotBlank() && it !in knownTags }
        .distinct()
        .map { TagBlockItem(tag = it, blocked = true) }
    return tagList + savedOnly
}
