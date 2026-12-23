package com.par9uet.jm.utils

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

internal const val CHECK_IN_SUCCESS_MESSAGE = "签到成功"
internal const val MAKEUP_CHECK_IN_SUCCESS_MESSAGE = "补签成功"

internal fun checkInSubmissionKey(userId: Int, date: LocalDate): String = "$userId|$date"

internal fun isMakeupDateAllowed(date: LocalDate, today: LocalDate): Boolean = !date.isAfter(today)

internal fun datePickerMillisToLocalDate(utcMillis: Long): LocalDate =
    Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()

internal fun localDateToDatePickerMillis(date: LocalDate): Long =
    date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

internal fun formatMakeupStatus(used: Int?, limit: Int?, available: Boolean?): String {
    if (used == null && limit == null && available == null) return "补签信息暂不可用"
    val availability = when (available) {
        true -> "当前可补签"
        false -> "当前不可补签"
        null -> "补签状态未知"
    }
    return if (used == null && limit == null) {
        availability
    } else {
        "补签额度：${used ?: "-"}/${limit ?: "-"} · $availability"
    }
}
