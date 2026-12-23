package com.par9uet.jm.repository.impl

import okhttp3.Cookie
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class EmbeddedClientManagerTest {

    @Test
    fun fingerprintIgnoresCookieOrderAndExpiration() {
        val first = cookie("AVS", "token-a", expiresAt = 1_000L)
        val second = cookie("PHPSESSID", "session-b", expiresAt = 2_000L)
        val reordered = listOf(
            cookie("PHPSESSID", "session-b", expiresAt = 9_000L),
            cookie("AVS", "token-a", expiresAt = 9_000L),
        )

        assertEquals(cookieFingerprint(listOf(first, second)), cookieFingerprint(reordered))
    }

    @Test
    fun fingerprintChangesWhenSessionCookieChanges() {
        val original = cookie("AVS", "token-a")
        val otherValue = cookie("AVS", "token-b")
        val otherDomain = cookie("AVS", "token-a", domain = "www.cdngwc.net")
        val otherPath = cookie("AVS", "token-a", path = "/api")

        assertNotEquals(cookieFingerprint(listOf(original)), cookieFingerprint(listOf(otherValue)))
        assertNotEquals(cookieFingerprint(listOf(original)), cookieFingerprint(listOf(otherDomain)))
        assertNotEquals(cookieFingerprint(listOf(original)), cookieFingerprint(listOf(otherPath)))
        assertNotEquals(cookieFingerprint(emptyList()), cookieFingerprint(listOf(original)))
    }

    @Test
    fun fingerprintDeduplicatesRepeatedCookies() {
        val cookie = cookie("AVS", "token-a")

        assertEquals(
            cookieFingerprint(listOf(cookie)),
            cookieFingerprint(listOf(cookie, cookie("AVS", "token-a", expiresAt = 9_000L))),
        )
    }

    @Test
    fun fingerprintChangesWhenCookieNameChanges() {
        val original = cookie("AVS", "token-a")
        val otherName = cookie("PHPSESSID", "token-a")

        assertNotEquals(cookieFingerprint(listOf(original)), cookieFingerprint(listOf(otherName)))
    }

    @Test
    fun chapterRequestPrefersClientCookiesAndFallsBackToStoredCookies() {
        val clientCookie = cookie("AVS", "client")
        val storedCookie = cookie("AVS", "stored")

        assertEquals(
            listOf(clientCookie),
            selectChapterRequestCookies(listOf(clientCookie), listOf(storedCookie)),
        )
        assertEquals(
            listOf(storedCookie),
            selectChapterRequestCookies(emptyList(), listOf(storedCookie)),
        )
        assertEquals(
            emptyList<Cookie>(),
            selectChapterRequestCookies(emptyList(), emptyList()),
        )
    }

    @Test
    fun formatsCookieHeaderForChapterRequest() {
        val cookies = listOf(
            cookie("AVS", "token-a"),
            cookie("PHPSESSID", "session-b"),
        )

        assertEquals("AVS=token-a; PHPSESSID=session-b", formatCookieHeader(cookies))
        assertEquals("", formatCookieHeader(emptyList()))
    }

    private fun cookie(
        name: String,
        value: String,
        domain: String = "www.cdnutc.cc",
        path: String = "/",
        expiresAt: Long = Long.MAX_VALUE,
    ): Cookie = Cookie.Builder()
        .name(name)
        .value(value)
        .domain(domain)
        .path(path)
        .expiresAt(expiresAt)
        .build()
}
