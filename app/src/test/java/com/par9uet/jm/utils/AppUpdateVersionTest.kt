package com.par9uet.jm.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateVersionTest {

    @Test
    fun normalizesTagPrefixesAndSuffixes() {
        assertEquals("1.2.6", normalizeVersion("v1.2.6"))
        assertEquals("1.2.6", normalizeVersion("V1.2.6"))
        assertEquals("1.2.6", normalizeVersion("  1.2.6  "))
        assertEquals("1.2.6", normalizeVersion("1.2.6-beta1"))
        assertEquals("1.2.6", normalizeVersion("1.2.6 更新"))
    }

    @Test
    fun comparesVersionsSegmentBySegment() {
        assertTrue(compareVersion("1.2.7", "1.2.6") > 0)
        assertTrue(compareVersion("1.3.0", "1.2.9") > 0)
        assertTrue(compareVersion("2.0", "1.9.9") > 0)
        assertTrue(compareVersion("1.2.6", "1.2.10") < 0)
        assertEquals(0, compareVersion("v1.2.6", "1.2.6"))
        assertEquals(0, compareVersion("1.2", "1.2.0"))
    }

    @Test
    fun treatsUnknownInstalledVersionAsNoUpdate() {
        assertFalse(isUpdateAvailable("1.2.6", UNKNOWN_APP_VERSION))
        assertFalse(isUpdateAvailable("1.2.6", ""))
    }

    @Test
    fun detectsUpdateOnlyForNewerRelease() {
        assertTrue(isUpdateAvailable("1.2.7", "1.2.6"))
        assertFalse(isUpdateAvailable("1.2.6", "1.2.6"))
        assertFalse(isUpdateAvailable("1.2.5", "1.2.6"))
    }

    @Test
    fun prefersApkAssetMatchingReleaseVersion() {
        val assets = listOf(
            ReleaseApkAsset("jm-mobile_v1.2.5_aaaa.apk", "https://example.com/old.apk"),
            ReleaseApkAsset("jm-mobile_v1.2.6_bbbb.apk", "https://example.com/new.apk"),
        )

        assertEquals("https://example.com/new.apk", selectApkAsset(assets, "v1.2.6")?.downloadUrl)
    }

    @Test
    fun fallsBackToFirstApkWhenNameDoesNotMatch() {
        val assets = listOf(
            ReleaseApkAsset("release.apk", "https://example.com/any.apk"),
            ReleaseApkAsset("notes.txt", "https://example.com/notes.txt"),
        )

        assertEquals("release.apk", selectApkAsset(assets, "1.2.6")?.name)
    }

    @Test
    fun ignoresReleaseWithoutDownloadableApk() {
        val assets = listOf(
            ReleaseApkAsset("notes.txt", "https://example.com/notes.txt"),
            ReleaseApkAsset("broken.apk", ""),
        )

        assertNull(selectApkAsset(assets, "1.2.6"))
        assertNull(selectApkAsset(emptyList(), "1.2.6"))
    }

    @Test
    fun defaultsToFirstMirrorAndFallsBackWhenUnknown() {
        assertEquals(APP_UPDATE_MIRROR_EDGEONE, findAppUpdateMirror("").id)
        assertEquals(APP_UPDATE_MIRROR_EDGEONE, findAppUpdateMirror("unknown").id)
        assertEquals(APP_UPDATE_MIRROR_WGET, findAppUpdateMirror(APP_UPDATE_MIRROR_WGET).id)
        assertEquals(
            "https://edgeone.gh-proxy.org/",
            findAppUpdateMirror(APP_UPDATE_MIRROR_EDGEONE).prefix
        )
    }

    @Test
    fun wrapsGithubUrlWithMirrorPrefix() {
        val apkUrl = "https://github.com/G1oow/jmcomic-next/releases/download/v1.2.21/a.apk"
        assertEquals(
            "https://wget.la/$apkUrl",
            wrapWithMirror(apkUrl, findAppUpdateMirror(APP_UPDATE_MIRROR_WGET))
        )
        assertEquals(apkUrl, wrapWithMirror(apkUrl, findAppUpdateMirror(APP_UPDATE_MIRROR_DIRECT)))
        assertEquals("", wrapWithMirror("", findAppUpdateMirror(APP_UPDATE_MIRROR_WGET)))
    }

    @Test
    fun downloadCandidatesTrySelectedMirrorThenBackupsThenDirect() {
        val apkUrl = "https://github.com/G1oow/jmcomic-next/releases/download/v1.2.21/a.apk"
        assertEquals(
            listOf(
                "https://hk.gh-proxy.org/$apkUrl",
                "https://edgeone.gh-proxy.org/$apkUrl",
                "https://wget.la/$apkUrl",
                apkUrl,
            ),
            appUpdateUrlCandidates(apkUrl, findAppUpdateMirror(APP_UPDATE_MIRROR_GH_PROXY))
        )
        assertEquals(
            listOf(apkUrl),
            appUpdateUrlCandidates(apkUrl, findAppUpdateMirror(APP_UPDATE_MIRROR_DIRECT))
        )
        assertTrue(appUpdateUrlCandidates("", findAppUpdateMirror(APP_UPDATE_MIRROR_WGET)).isEmpty())
    }

    @Test
    fun checkCandidatesSkipMirrorsWithoutApiProxy() {
        val apiUrl = "https://api.github.com/repos/G1oow/jmcomic-next/releases/latest"
        // wget.la 不代理 API：跳过它，但其它镜像仍然作为备用
        assertEquals(
            listOf(
                "https://edgeone.gh-proxy.org/$apiUrl",
                "https://hk.gh-proxy.org/$apiUrl",
                apiUrl,
            ),
            appUpdateCheckCandidates(apiUrl, findAppUpdateMirror(APP_UPDATE_MIRROR_WGET))
        )
        assertEquals(
            listOf(
                "https://edgeone.gh-proxy.org/$apiUrl",
                "https://hk.gh-proxy.org/$apiUrl",
                apiUrl,
            ),
            appUpdateCheckCandidates(apiUrl, findAppUpdateMirror(APP_UPDATE_MIRROR_EDGEONE))
        )
        assertEquals(
            listOf(
                "https://hk.gh-proxy.org/$apiUrl",
                "https://edgeone.gh-proxy.org/$apiUrl",
                apiUrl,
            ),
            appUpdateCheckCandidates(apiUrl, findAppUpdateMirror(APP_UPDATE_MIRROR_GH_PROXY))
        )
    }
}
