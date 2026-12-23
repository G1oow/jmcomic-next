package com.par9uet.jm.repository.impl

import com.par9uet.jm.data.models.CollectComicOrderFilter
import io.github.jukomu.jmcomic.api.enums.FavoriteOrderBy
import io.github.jukomu.jmcomic.api.model.JmDailyCheckInRecordItem
import io.github.jukomu.jmcomic.api.model.JmDailyCheckInResult
import io.github.jukomu.jmcomic.api.model.JmDailyCheckInStatus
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
}
