package com.par9uet.jm.repository.impl

import com.par9uet.jm.data.models.CollectComicOrderFilter
import com.par9uet.jm.data.models.TagBlockItem
import io.github.jukomu.jmcomic.api.enums.FavoriteOrderBy
import io.github.jukomu.jmcomic.api.model.JmDailyCheckInMonth
import io.github.jukomu.jmcomic.api.model.JmDailyCheckInOption
import io.github.jukomu.jmcomic.api.model.JmDailyCheckInRecordItem
import io.github.jukomu.jmcomic.api.model.JmDailyCheckInResult
import io.github.jukomu.jmcomic.api.model.JmDailyCheckInStatus
import io.github.jukomu.jmcomic.api.model.JmTagBlock
import io.github.jukomu.jmcomic.api.model.JmTagBlockStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UserRepositoryImplTest {

    @Test
    fun mapsCheckInResultMessage() {
        val response = JmDailyCheckInResult("签到成功，获得 10 金币", 10, 20).toSignInResponse()

        assertEquals("签到成功，获得 10 金币", response.msg)
    }

    @Test
    fun fallsBackWhenCheckInMessageIsBlank() {
        assertEquals("签到成功", JmDailyCheckInResult("  ", null, null).toSignInResponse().msg)
        assertEquals("签到成功", JmDailyCheckInResult(null, null, null).toSignInResponse().msg)
    }

    @Test
    fun mapsCheckInResultRewards() {
        val response = JmDailyCheckInResult("Jcoin:70 EXP:70", 70, 70).toSignInResponse()

        assertEquals("Jcoin:70 EXP:70", response.msg)
        assertEquals(70, response.coin)
        assertEquals(70, response.exp)
    }

    @Test
    fun mapsCheckInStatusMakeupFieldsAndNullableRecords() {
        val status = JmDailyCheckInStatus(
            7,
            "10",
            "20",
            "30",
            "40",
            "活动",
            "pc",
            "phone",
            "10%",
            listOf(
                listOf(
                    JmDailyCheckInRecordItem("01", true, true),
                    JmDailyCheckInRecordItem("02", null, false),
                )
            ),
            1,
            3,
            true,
        )

        val response = status.toSignInDataResponse()
        val data = response.toSignData()

        assertEquals(7, response.daily_id)
        assertEquals(1, response.makeup_used)
        assertEquals(3, response.makeup_limit)
        assertTrue(response.makeup_available == true)
        assertEquals(1, data.makeupUsed)
        assertEquals(3, data.makeupLimit)
        assertTrue(data.makeupAvailable == true)
        assertTrue(data.dateMap.getValue(1).isSign)
        assertTrue(data.dateMap.getValue(1).hasExtraBonus)
        assertFalse(data.dateMap.getValue(2).isSign)
    }

    @Test
    fun mapsMissingMakeupFieldsAsNull() {
        val status = JmDailyCheckInStatus(
            7,
            "10",
            "20",
            "30",
            "40",
            "活动",
            "pc",
            "phone",
            "10%",
            emptyList(),
            null,
            null,
            null,
        )

        val data = status.toSignInDataResponse().toSignData()

        assertNull(data.makeupUsed)
        assertNull(data.makeupLimit)
        assertNull(data.makeupAvailable)
        assertTrue(data.dateMap.isEmpty())
    }

    @Test
    fun mapsCheckInHistoryOptionsKeepingServerOrder() {
        val options = listOf(
            JmDailyCheckInOption("2025"),
            JmDailyCheckInOption("2024"),
        ).map { it.toSignInHistoryOption() }

        assertEquals(listOf("2025", "2024"), options.map { it.title })
    }

    @Test
    fun mapsCheckInHistoryMonthWithImage() {
        val month = JmDailyCheckInMonth(
            "12",
            "2025",
            "12",
            "https://example.com/daily/2025-12.jpg",
        ).toSignInHistoryMonth()

        assertEquals("12", month.id)
        assertEquals("2025", month.year)
        assertEquals("12", month.month)
        assertEquals("https://example.com/daily/2025-12.jpg", month.img)
    }

    @Test
    fun mapsCheckInHistoryMonthMissingOrBlankImageAsNull() {
        assertNull(JmDailyCheckInMonth("1", "2025", "1", null).toSignInHistoryMonth().img)
        assertNull(JmDailyCheckInMonth("2", "2025", "2", "  ").toSignInHistoryMonth().img)
    }

    @Test
    fun rejectsBlankCheckInHistoryFilter() {
        assertNull(signInHistoryFilterError("2025"))
        assertEquals("签到年份筛选条件不能为空", signInHistoryFilterError(null))
        assertEquals("签到年份筛选条件不能为空", signInHistoryFilterError(""))
        assertEquals("签到年份筛选条件不能为空", signInHistoryFilterError("  "))
    }

    @Test
    fun mapsCollectTimeToFavoriteTimeOrder() {
        assertEquals(
            FavoriteOrderBy.FAVORITE_TIME,
            CollectComicOrderFilter.COLLECT_TIME.toEmbeddedFavoriteOrderBy()
        )
    }

    @Test
    fun mapsUpdateTimeToUpdateTimeOrder() {
        assertEquals(
            FavoriteOrderBy.UPDATE_TIME,
            CollectComicOrderFilter.UPDATE_TIME.toEmbeddedFavoriteOrderBy()
        )
    }

    @Test
    fun buildsFavoriteQueryWithNativeOrderAndFolder() {
        val query = buildFavoriteQuery(
            page = 2,
            order = CollectComicOrderFilter.UPDATE_TIME,
            folderId = 7,
        )

        assertEquals(2, query.page)
        assertEquals(7, query.folderId)
        assertEquals(FavoriteOrderBy.UPDATE_TIME, query.orderBy)
    }

    @Test
    fun favoriteCacheKeyChangesWhenOrderFolderOrSessionChanges() {
        val collectKey = buildFavoritePageCacheKey(
            source = "embedded",
            page = 1,
            order = CollectComicOrderFilter.COLLECT_TIME,
            folderId = 0,
            sessionFingerprint = "session-a",
        )
        val sameKey = buildFavoritePageCacheKey(
            source = "embedded",
            page = 1,
            order = CollectComicOrderFilter.COLLECT_TIME,
            folderId = 0,
            sessionFingerprint = "session-a",
        )
        val updateOrderKey = buildFavoritePageCacheKey(
            source = "embedded",
            page = 1,
            order = CollectComicOrderFilter.UPDATE_TIME,
            folderId = 0,
            sessionFingerprint = "session-a",
        )
        val folderKey = buildFavoritePageCacheKey(
            source = "embedded",
            page = 1,
            order = CollectComicOrderFilter.COLLECT_TIME,
            folderId = 3,
            sessionFingerprint = "session-a",
        )
        val otherSessionKey = buildFavoritePageCacheKey(
            source = "embedded",
            page = 1,
            order = CollectComicOrderFilter.COLLECT_TIME,
            folderId = 0,
            sessionFingerprint = "session-b",
        )

        assertEquals(collectKey, sameKey)
        assertNotEquals(collectKey, updateOrderKey)
        assertNotEquals(collectKey, folderKey)
        assertNotEquals(collectKey, otherSessionKey)
    }

    @Test
    fun favoriteCacheKeyDistinguishesSourceAndPage() {
        val embeddedFirstPage = buildFavoritePageCacheKey(
            source = "embedded",
            page = 1,
            order = CollectComicOrderFilter.COLLECT_TIME,
            folderId = 0,
            sessionFingerprint = "session-a",
        )
        val networkFirstPage = buildFavoritePageCacheKey(
            source = "network",
            page = 1,
            order = CollectComicOrderFilter.COLLECT_TIME,
            folderId = 0,
            sessionFingerprint = "session-a",
        )
        val embeddedSecondPage = buildFavoritePageCacheKey(
            source = "embedded",
            page = 2,
            order = CollectComicOrderFilter.COLLECT_TIME,
            folderId = 0,
            sessionFingerprint = "session-a",
        )

        assertNotEquals(embeddedFirstPage, networkFirstPage)
        assertNotEquals(embeddedFirstPage, embeddedSecondPage)
    }

    @Test
    fun mapsTagBlockStatusFields() {
        val status = JmTagBlockStatus(
            true,
            true,
            9,
            true,
            "账号已解锁",
            "2026-12-01 10:00",
            "2026-12-08 10:00",
            "保存后 7 天内不可再次编辑",
            "2026-12-01 10:05",
            listOf("NTR", "猎奇"),
            listOf(
                JmTagBlock("纯爱", false),
                JmTagBlock("NTR", true),
            ),
        )

        val state = status.toTagBlockState()

        assertTrue(state.editable)
        assertTrue(state.unlocked)
        assertEquals(9, state.level)
        assertTrue(state.levelOk)
        assertTrue(state.canEdit)
        assertEquals("账号已解锁", state.lockReason)
        assertEquals("2026-12-01 10:00", state.lastConfirmAt)
        assertEquals("2026-12-08 10:00", state.nextEditableAt)
        assertEquals("保存后 7 天内不可再次编辑", state.confirmNextPreview)
        assertEquals("2026-12-01 10:05", state.updatedAtDisplay)
        assertEquals(listOf("NTR", "猎奇"), state.savedTags)
        assertEquals(
            listOf(
                TagBlockItem("纯爱", false),
                TagBlockItem("NTR", true),
            ),
            state.tagList,
        )
    }

    @Test
    fun mapsMissingTagBlockTextsAndListsAsBlank() {
        val status = JmTagBlockStatus(
            false,
            false,
            7,
            false,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
        )

        val state = status.toTagBlockState()

        assertFalse(state.canEdit)
        assertEquals(7, state.level)
        assertEquals("", state.lockReason)
        assertEquals("", state.lastConfirmAt)
        assertEquals("", state.nextEditableAt)
        assertEquals("", state.confirmNextPreview)
        assertEquals("", state.updatedAtDisplay)
        assertTrue(state.savedTags.isEmpty())
        assertTrue(state.tagList.isEmpty())
    }

    @Test
    fun mapsTagBlockStatusFiltersBlankSavedTags() {
        val status = JmTagBlockStatus(
            true,
            true,
            8,
            true,
            "ok",
            "last",
            "next",
            "preview",
            "updated",
            listOf("NTR", " ", "", "猎奇"),
            null,
        )

        val state = status.toTagBlockState()

        assertEquals(listOf("NTR", "猎奇"), state.savedTags)
        assertTrue(state.tagList.isEmpty())
        assertTrue(state.canEdit)
    }

    @Test
    fun validatesBlockedTagPayloadForAccountTagSave() {
        assertNull(tagBlockSaveValidationError(emptyList()))
        assertNull(tagBlockSaveValidationError(listOf("NTR", "猎奇")))
        assertEquals("屏蔽标签不能为空", tagBlockSaveValidationError(listOf("NTR", " ")))
        assertEquals("屏蔽标签不能为空", tagBlockSaveValidationError(listOf("")))
    }
}
