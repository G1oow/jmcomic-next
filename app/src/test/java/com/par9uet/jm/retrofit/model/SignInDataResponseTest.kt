package com.par9uet.jm.retrofit.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignInDataResponseTest {

    @Test
    fun mapsRecordItemsByTwoDigitDayInsteadOfFlattenIndex() {
        val response = SignInDataResponse(
            daily_id = 7,
            three_days_coin = "10",
            three_days_exp = "20",
            seven_days_coin = "30",
            seven_days_exp = "40",
            event_name = "活动",
            background_pc = "",
            background_phone = "",
            currentProgress = "10%",
            record = listOf(
                listOf(
                    SignInDataResponse.RecordItem(date = "05", signed = true, bonus = true),
                    SignInDataResponse.RecordItem(date = "02", signed = null, bonus = false),
                ),
                listOf(
                    SignInDataResponse.RecordItem(date = "10", signed = false, bonus = false),
                ),
            ),
            makeup_used = 1,
            makeup_limit = 3,
            makeup_available = true,
        )

        val data = response.toSignData()

        assertEquals(1, data.makeupUsed)
        assertEquals(3, data.makeupLimit)
        assertTrue(data.makeupAvailable == true)
        assertEquals(setOf(2, 5, 10), data.dateMap.keys)
        assertTrue(data.dateMap.getValue(5).isSign)
        assertTrue(data.dateMap.getValue(5).hasExtraBonus)
        assertFalse(data.dateMap.getValue(2).isSign)
        assertFalse(data.dateMap.getValue(10).isSign)
    }

    @Test
    fun skipsInvalidRecordDatesAndKeepsMissingMakeupFieldsNull() {
        val response = SignInDataResponse(
            daily_id = 1,
            three_days_coin = "0",
            three_days_exp = "0",
            seven_days_coin = "0",
            seven_days_exp = "0",
            event_name = "",
            background_pc = "",
            background_phone = "",
            currentProgress = "",
            record = listOf(
                listOf(
                    SignInDataResponse.RecordItem(date = "", signed = true, bonus = false),
                    SignInDataResponse.RecordItem(date = "32", signed = true, bonus = false),
                    SignInDataResponse.RecordItem(date = "abc", signed = true, bonus = false),
                    SignInDataResponse.RecordItem(date = "01", signed = true, bonus = false),
                )
            ),
        )

        val data = response.toSignData()

        assertEquals(setOf(1), data.dateMap.keys)
        assertNull(data.makeupUsed)
        assertNull(data.makeupLimit)
        assertNull(data.makeupAvailable)
    }
}
