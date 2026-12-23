package com.par9uet.jm.data.models

data class SignInHistoryOption(
    val title: String,
)

data class SignInHistoryMonth(
    val id: String,
    val year: String,
    val month: String,
    val img: String? = null,
)
