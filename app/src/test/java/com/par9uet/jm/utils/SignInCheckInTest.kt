package com.par9uet.jm.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SignInCheckInTest {

    @Test
    fun allowsOnlyMakeupDatesNoLaterThanToday() {
        val today = LocalDate.of(2026, 2, 10)

        assertTrue(isMakeupDateAllowed(today.minusDays(1), today))
        assertTrue(isMakeupDateAllowed(today, today))
        assertFalse(isMakeupDateAllowed(today.plusDays(1), today))
    }

    @Test
    fun roundTripsDatePickerUtcMillis() {
        val date = LocalDate.of(2026, 2, 10)

        val millis = localDateToDatePickerMillis(date)

        assertEquals(date, datePickerMillisToLocalDate(millis))
    }

    @Test
    fun formatsMakeupStatusWithQuotaAndAvailability() {
        assertEquals("补签额度：1/3 · 当前可补签", formatMakeupStatus(1, 3, true))
        assertEquals("补签额度：3/3 · 当前不可补签", formatMakeupStatus(3, 3, false))
        assertEquals("补签额度：1/- · 补签状态未知", formatMakeupStatus(1, null, null))
        assertEquals("当前可补签", formatMakeupStatus(null, null, true))
        assertEquals("补签信息暂不可用", formatMakeupStatus(null, null, null))
    }

    @Test
    fun usesUtcDayBoundariesForDatePickerMillis() {
        val date = LocalDate.of(2026, 2, 10)

        assertEquals(1_770_681_600_000L, localDateToDatePickerMillis(date))
        assertEquals(date, datePickerMillisToLocalDate(1_770_681_600_000L))
        assertEquals(
            LocalDate.of(2026, 2, 9),
            datePickerMillisToLocalDate(1_770_681_600_000L - 1),
        )
    }

    @Test
    fun formatsMakeupStatusWithPartialFields() {
        assertEquals("补签额度：-/3 · 当前不可补签", formatMakeupStatus(null, 3, false))
        assertEquals("补签额度：1/- · 补签状态未知", formatMakeupStatus(1, null, null))
        assertEquals("当前不可补签", formatMakeupStatus(null, null, false))
    }

    @Test
    fun buildsUserScopedSubmissionKey() {
        val date = LocalDate.of(2026, 2, 10)

        assertEquals(checkInSubmissionKey(1, date), checkInSubmissionKey(1, date))
        assertNotEquals(checkInSubmissionKey(1, date), checkInSubmissionKey(2, date))
        assertNotEquals(checkInSubmissionKey(1, date), checkInSubmissionKey(1, date.plusDays(1)))
    }
}
