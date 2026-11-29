package com.par9uet.jm.repository.impl

import com.google.gson.JsonParser
import io.github.jukomu.jmcomic.api.model.JmPhoto
import io.github.jukomu.jmcomic.core.constant.JmConstants
import io.github.jukomu.jmcomic.core.crypto.JmCryptoTool
import io.github.jukomu.jmcomic.core.parser.ApiParser

sealed class EmbeddedChapterParseResult {
    data class Success(val photo: JmPhoto) : EmbeddedChapterParseResult()
    data class NotFound(val reason: String) : EmbeddedChapterParseResult()
    data class Failure(val reason: String) : EmbeddedChapterParseResult()
}

/**
 * 解析内置 API `/chapter?id=<id>` 的原始响应体，直接解密并构造 [JmPhoto]。
 *
 * `JmApiClient.getPhoto()` 内部会在 `/chapter` 之后强行请求 `/chapter_view_template`
 * 以提取 `scramble_id`；当大陆直连节点对该 HTML 端点返回 404 时会导致整次获取失败。
 * 这里直接复用库内的解密与 `ApiParser.parsePhoto()`，在 JSON 缺失 `scramble_id` 时
 * 回退到官方固定阈值 [JmConstants.SCRAMBLE_220980]，完全消除对 `/chapter_view_template`
 * 的强依赖。
 */
internal fun parseEmbeddedChapterResponse(
    responseBody: String,
    timestamp: String,
    fallbackScrambleId: Int = JmConstants.SCRAMBLE_220980,
): EmbeddedChapterParseResult {
    if (responseBody.isBlank()) {
        return EmbeddedChapterParseResult.Failure("章节响应为空")
    }
    val root = try {
        JsonParser.parseString(responseBody).takeIf { it.isJsonObject }?.asJsonObject
    } catch (error: Exception) {
        return EmbeddedChapterParseResult.Failure("章节响应不是有效 JSON：${error.message ?: "格式错误"}")
    } ?: return EmbeddedChapterParseResult.Failure("章节响应结构异常")

    val code = root.get("code")?.takeIf { !it.isJsonNull }?.let { element ->
        runCatching { element.asInt }.getOrNull()
    }
    if (code != 200) {
        val errorMsg = root.get("errorMsg")
            ?.takeIf { !it.isJsonNull }
            ?.let { runCatching { it.asString }.getOrNull() }
            ?.takeIf { it.isNotBlank() }
        return EmbeddedChapterParseResult.Failure(
            errorMsg ?: "章节接口返回错误码：${code ?: "未知"}"
        )
    }

    val dataElement = root.get("data")?.takeIf { !it.isJsonNull }
        ?: return EmbeddedChapterParseResult.Failure("章节接口未返回数据")
    val encodedData = runCatching { dataElement.asString }.getOrNull().orEmpty()
    if (encodedData.isBlank() || encodedData == "[]") {
        return EmbeddedChapterParseResult.NotFound("章节内容不存在或已被移除")
    }

    val decodedJson = try {
        JmCryptoTool.decryptApiResponse(encodedData, timestamp, JmConstants.APP_DATA_SECRET)
    } catch (error: Exception) {
        return EmbeddedChapterParseResult.Failure("章节数据解密失败：${error.message ?: "未知错误"}")
    }

    if (decodedJson.contains("\"name\":null") && decodedJson.contains("\"images\":[]")) {
        return EmbeddedChapterParseResult.NotFound("章节不存在")
    }

    val decodedObj = try {
        JsonParser.parseString(decodedJson).takeIf { it.isJsonObject }?.asJsonObject
    } catch (error: Exception) {
        return EmbeddedChapterParseResult.Failure("解密后的章节 JSON 无效：${error.message ?: "格式错误"}")
    } ?: return EmbeddedChapterParseResult.Failure("解密后的章节结构异常")

    val scrambleId = decodedObj.get("scramble_id")
        ?.takeIf { !it.isJsonNull }
        ?.let { runCatching { it.asString }.getOrNull() }
        ?.trim()
        ?.takeIf { it.isNotBlank() && it != "0" }
        ?: fallbackScrambleId.toString()

    return try {
        val photo = ApiParser.parsePhoto(decodedJson, scrambleId)
        if (photo.images().isNullOrEmpty()) {
            EmbeddedChapterParseResult.Failure("章节接口返回的图片列表为空")
        } else {
            EmbeddedChapterParseResult.Success(photo)
        }
    } catch (error: Exception) {
        EmbeddedChapterParseResult.Failure("解析章节图片失败：${error.message ?: "未知错误"}")
    }
}

/**
 * 校验内置 API `/setting` 响应体是否来自真实可用的 JM API 节点（排除返回 404/HTML 劫持页的假可用线路）。
 */
internal fun isValidEmbeddedSettingResponse(responseBody: String): Boolean {
    if (responseBody.isBlank()) return false
    val root = runCatching {
        JsonParser.parseString(responseBody).takeIf { it.isJsonObject }?.asJsonObject
    }.getOrNull() ?: return false
    val code = root.get("code")?.takeIf { !it.isJsonNull }?.let {
        runCatching { it.asInt }.getOrNull()
    }
    return code == 200 && root.has("data") && !root.get("data").isJsonNull
}
