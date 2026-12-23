package com.par9uet.jm.repository.impl

import com.par9uet.jm.data.models.CollectComicOrderFilter
import io.github.jukomu.jmcomic.api.enums.FavoriteOrderBy
import io.github.jukomu.jmcomic.api.model.JmDailyCheckInResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
