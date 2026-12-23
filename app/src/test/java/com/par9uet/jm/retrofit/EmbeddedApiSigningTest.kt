package com.par9uet.jm.retrofit

import io.github.jukomu.jmcomic.core.constant.JmConstants
import io.github.jukomu.jmcomic.core.crypto.JmCryptoTool
import org.junit.Assert.assertEquals
import org.junit.Test

class EmbeddedApiSigningTest {

    @Test
    fun usesEmptyVersionForGetRequests() {
        val timestamp = "1760000000"
        val (token, tokenParam) = embeddedApiToken(timestamp, "GET")

        assertEquals(JmCryptoTool.md5Hex(timestamp + JmConstants.APP_TOKEN_SECRET), token)
        assertEquals("$timestamp,", tokenParam)
    }

    @Test
    fun usesAppApiVersionForPostRequests() {
        val timestamp = "1760000000"
        val (token, tokenParam) = embeddedApiToken(timestamp, "POST")

        assertEquals(JmCryptoTool.md5Hex(timestamp + JmConstants.APP_TOKEN_SECRET), token)
        assertEquals("$timestamp,$APP_API_VERSION", tokenParam)
        assertEquals("2.1.15", APP_API_VERSION)
    }
}
