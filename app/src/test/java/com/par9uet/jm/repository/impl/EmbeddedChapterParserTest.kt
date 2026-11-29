package com.par9uet.jm.repository.impl

import io.github.jukomu.jmcomic.core.constant.JmConstants
import io.github.jukomu.jmcomic.core.crypto.JmCryptoTool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

class EmbeddedChapterParserTest {

    private fun encryptApiData(plainJson: String, timestamp: String): String {
        val keyBytes = JmCryptoTool.md5Hex(timestamp + JmConstants.APP_DATA_SECRET)
            .toByteArray(StandardCharsets.UTF_8)
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"))
        val encrypted = cipher.doFinal(plainJson.toByteArray(StandardCharsets.UTF_8))
        return Base64.getEncoder().encodeToString(encrypted)
    }

    @Test
    fun parsesEncryptedChapterWithoutTemplateRequestUsingDefaultScrambleId() {
        val ts = "1740000000"
        val chapterJson = """
            {
              "id": "512345",
              "name": "第1话",
              "series_id": "512340",
              "series": [{"id": "512345", "name": "第1话", "sort": "1"}],
              "images": ["00001.webp", "00002.webp"]
            }
        """.trimIndent()
        val body = """{"code":200,"data":"${encryptApiData(chapterJson, ts)}"}"""

        val result = parseEmbeddedChapterResponse(body, ts)

        assertTrue(result is EmbeddedChapterParseResult.Success)
        val photo = (result as EmbeddedChapterParseResult.Success).photo
        assertEquals("512345", photo.id())
        assertEquals(JmConstants.SCRAMBLE_220980.toString(), photo.scrambleId())
        assertEquals(2, photo.images().size)
        assertEquals("512345", photo.images()[0].photoId())
    }

    @Test
    fun preservesExplicitScrambleIdFromChapterJson() {
        val ts = "1740000123"
        val chapterJson = """
            {
              "id": "600001",
              "name": "测试章",
              "series_id": "600000",
              "scramble_id": "268850",
              "images": ["00001.jpg"]
            }
        """.trimIndent()
        val body = """{"code":200,"data":"${encryptApiData(chapterJson, ts)}"}"""

        val result = parseEmbeddedChapterResponse(body, ts)

        assertTrue(result is EmbeddedChapterParseResult.Success)
        val photo = (result as EmbeddedChapterParseResult.Success).photo
        assertEquals("268850", photo.scrambleId())
        assertEquals(1, photo.images().size)
    }

    @Test
    fun returnsNotFoundWhenChapterDataIsEmptyArray() {
        val body = """{"code":200,"data":"[]"}"""

        val result = parseEmbeddedChapterResponse(body, "1740000000")

        assertTrue(result is EmbeddedChapterParseResult.NotFound)
    }

    @Test
    fun returnsFailureForHtmlErrorPageOrNon200ApiCode() {
        val htmlResult = parseEmbeddedChapterResponse("<html>404 Not Found</html>", "1740000000")
        assertTrue(htmlResult is EmbeddedChapterParseResult.Failure)

        val apiErrorResult = parseEmbeddedChapterResponse("""{"code":404,"errorMsg":"not found"}""", "1740000000")
        assertTrue(apiErrorResult is EmbeddedChapterParseResult.Failure)
    }

    @Test
    fun validatesEmbeddedSettingJsonAndRejectsHtmlHijackPage() {
        assertTrue(isValidEmbeddedSettingResponse("""{"code":200,"data":"encryptedPayload"}"""))
        assertFalse(isValidEmbeddedSettingResponse("""{"code":404,"data":""}"""))
        assertFalse(isValidEmbeddedSettingResponse("<!DOCTYPE html><html>404</html>"))
        assertFalse(isValidEmbeddedSettingResponse(""))
    }

    @Test
    fun normalizesAndMergesDomainCandidatesWithPreferredFirst() {
        assertEquals("www.example.com", normalizeDomainHost(" https://www.example.com/setting "))
        assertNull(normalizeDomainHost("   "))

        val merged = mergeDomainCandidates(
            preferred = "https://fast.example.com/",
            primary = listOf("a.example.com", "fast.example.com"),
            fallback = listOf("b.example.com", "a.example.com"),
        )
        assertEquals(listOf("fast.example.com", "a.example.com", "b.example.com"), merged)
    }
}
