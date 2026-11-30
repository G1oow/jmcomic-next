package com.par9uet.jm.utils

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.par9uet.jm.data.models.Comic

fun normalizeBlockedTag(value: String): String {
    return value.trim()
}

fun normalizeBlockedTagList(tags: List<String>): List<String> {
    return tags.map(::normalizeBlockedTag)
        .filter { it.isNotBlank() }
        .distinctBy { it.lowercase() }
}

/**
 * 旧版本把屏蔽标签拆成 blockedTagList、blockedTagTemplateList（排除模板）和
 * homeExcludedTags（首页标签排除）三份配置。升级时从原始 JSON 中取出这些字段并合并，
 * 保证用户已有的屏蔽标签不丢失，之后只保留 blockedTagList 一份。
 */
fun parseLegacyBlockedTags(rawJson: String?): List<String> {
    if (rawJson.isNullOrBlank()) return emptyList()
    return runCatching {
        val root = JsonParser.parseString(rawJson).asJsonObject
        normalizeBlockedTagList(
            root.stringList("blockedTagList") +
                root.stringList("homeExcludedTags") +
                root.array("blockedTagTemplateList").flatMap { it.stringList("tagList") }
        )
    }.getOrDefault(emptyList())
}

private fun JsonObject.array(name: String): List<JsonObject> {
    val element = get(name) ?: return emptyList()
    if (!element.isJsonArray) return emptyList()
    return element.asJsonArray.mapNotNull { item -> item.takeIf { it.isJsonObject }?.asJsonObject }
}

private fun JsonObject.stringList(name: String): List<String> {
    val element = get(name) ?: return emptyList()
    if (!element.isJsonArray) return emptyList()
    return element.asJsonArray.mapNotNull { item ->
        item.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString
    }
}

fun Comic.isBlockedByTags(blockedTags: List<String>): Boolean {
    val normalizedBlockedTags = normalizeBlockedTagList(blockedTags)
    if (normalizedBlockedTags.isEmpty()) return false
    val blockedSet = normalizedBlockedTags.map { it.lowercase() }.toSet()
    return (tagList + roleList + workList)
        .map { it.trim().lowercase() }
        .any { it in blockedSet }
}

fun List<Comic>.filterBlockedTags(blockedTags: List<String>): List<Comic> {
    if (blockedTags.isEmpty()) return this
    return filterNot { it.isBlockedByTags(blockedTags) }
}