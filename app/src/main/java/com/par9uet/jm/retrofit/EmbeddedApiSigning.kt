package com.par9uet.jm.retrofit

import io.github.jukomu.jmcomic.core.constant.JmConstants
import io.github.jukomu.jmcomic.core.crypto.JmCryptoTool

/**
 * 生成内置 API 请求的 token 与 tokenparam。
 * v2.0.0 起 GET 请求的版本段为空，POST 等写请求携带 [APP_API_VERSION]。
 */
internal fun embeddedApiToken(timestamp: String, method: String): Pair<String, String> {
    val version = if (method.equals("GET", ignoreCase = true)) "" else APP_API_VERSION
    val (token, tokenParam) = JmCryptoTool.generateToken(timestamp, JmConstants.APP_TOKEN_SECRET, version)
    return token to tokenParam
}
