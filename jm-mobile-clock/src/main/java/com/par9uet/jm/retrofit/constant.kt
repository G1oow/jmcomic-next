package com.par9uet.jm.retrofit

import com.par9uet.jm.utils.md5

val API_TS = System.currentTimeMillis() / 1000
// 官方 APP API 版本号（请求头 tokenparam 的第二段），内置与网络两种模式共用这一处
const val APP_API_VERSION = "2.1.13"
const val API_TOKEN_SECRET = "185Hcomic3PAPP7R"
val API_TOKEN_HASH = md5("${API_TS}${API_TOKEN_SECRET}")