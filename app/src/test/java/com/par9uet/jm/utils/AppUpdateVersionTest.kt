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
    fun parsesAutoAndUnknownPreferenceAsAuto() {
        assertNull(parseAppUpdateMirrorPreference(APP_UPDATE_MIRROR_AUTO))
        assertNull(parseAppUpdateMirrorPreference(""))
        assertNull(parseAppUpdateMirrorPreference(null))
        assertNull(parseAppUpdateMirrorPreference("unknown"))
        assertEquals(APP_UPDATE_MIRROR_WGET, parseAppUpdateMirrorPreference(APP_UPDATE_MIRROR_WGET)?.id)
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
                "https://gh.monlor.com/$apkUrl",
                "https://hub.ddayh.com/$apkUrl",
                "https://ghproxy.053000.xyz/$apkUrl",
                "https://gh-proxy.com/$apkUrl",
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
        // monlor / ddayh / 053000 不代理 API：跳过它们，其他可用镜像 + 直连兜底
        assertEquals(
            listOf(
                "https://edgeone.gh-proxy.org/$apiUrl",
                "https://hk.gh-proxy.org/$apiUrl",
                "https://wget.la/$apiUrl",
                "https://gh-proxy.com/$apiUrl",
                apiUrl,
            ),
            appUpdateCheckCandidates(apiUrl, findAppUpdateMirror(APP_UPDATE_MIRROR_MONLOR))
        )
        assertEquals(
            listOf(
                "https://edgeone.gh-proxy.org/$apiUrl",
                "https://hk.gh-proxy.org/$apiUrl",
                "https://wget.la/$apiUrl",
                "https://gh-proxy.com/$apiUrl",
                apiUrl,
            ),
            appUpdateCheckCandidates(apiUrl, findAppUpdateMirror(APP_UPDATE_MIRROR_EDGEONE))
        )
        assertEquals(
            listOf(
                "https://hk.gh-proxy.org/$apiUrl",
                "https://edgeone.gh-proxy.org/$apiUrl",
                "https://wget.la/$apiUrl",
                "https://gh-proxy.com/$apiUrl",
                apiUrl,
            ),
            appUpdateCheckCandidates(apiUrl, findAppUpdateMirror(APP_UPDATE_MIRROR_GH_PROXY))
        )
        // wget.la 能代理 API，选中时作为首选而不是跳过
        assertEquals(
            listOf(
                "https://wget.la/$apiUrl",
                "https://edgeone.gh-proxy.org/$apiUrl",
                "https://hk.gh-proxy.org/$apiUrl",
                "https://gh-proxy.com/$apiUrl",
                apiUrl,
            ),
            appUpdateCheckCandidates(apiUrl, findAppUpdateMirror(APP_UPDATE_MIRROR_WGET))
        )
        // 手动选直连：不回退镜像
        assertEquals(
            listOf(apiUrl),
            appUpdateCheckCandidates(apiUrl, findAppUpdateMirror(APP_UPDATE_MIRROR_DIRECT))
        )
    }

    @Test
    fun autoModeUsesSpeedRankingThenRemainingMirrorsAndDirect() {
        val apiUrl = "https://api.github.com/repos/G1oow/jmcomic-next/releases/latest"
        val ranked = listOf(
            findAppUpdateMirror(APP_UPDATE_MIRROR_GH_PROXY_COM),
            findAppUpdateMirror(APP_UPDATE_MIRROR_MONLOR),
            findAppUpdateMirror(APP_UPDATE_MIRROR_WGET),
        )
        // 检查更新只保留能代理 API 的排名项，monlor 被过滤，其余镜像补齐后直连垫底
        assertEquals(
            listOf(
                "https://gh-proxy.com/$apiUrl",
                "https://wget.la/$apiUrl",
                "https://edgeone.gh-proxy.org/$apiUrl",
                "https://hk.gh-proxy.org/$apiUrl",
                apiUrl,
            ),
            appUpdateCheckCandidates(apiUrl, selected = null, ranked = ranked)
        )
        // 下载不按 API 能力过滤，排名项全部生效
        val apkUrl = "https://github.com/G1oow/jmcomic-next/releases/download/v1.2.21/a.apk"
        assertEquals(
            listOf(
                "https://gh-proxy.com/$apkUrl",
                "https://gh.monlor.com/$apkUrl",
                "https://edgeone.gh-proxy.org/$apkUrl",
                "https://hk.gh-proxy.org/$apkUrl",
                "https://wget.la/$apkUrl",
                "https://hub.ddayh.com/$apkUrl",
                "https://ghproxy.053000.xyz/$apkUrl",
                apkUrl,
            ),
            appUpdateUrlCandidates(
                apkUrl,
                selected = null,
                ranked = listOf(
                    findAppUpdateMirror(APP_UPDATE_MIRROR_GH_PROXY_COM),
                    findAppUpdateMirror(APP_UPDATE_MIRROR_MONLOR),
                ),
            )
        )
        // 没有测速结果时按声明顺序兜底
        assertEquals(
            listOf(
                "https://edgeone.gh-proxy.org/$apiUrl",
                "https://hk.gh-proxy.org/$apiUrl",
                "https://wget.la/$apiUrl",
                "https://gh-proxy.com/$apiUrl",
                apiUrl,
            ),
            appUpdateCheckCandidates(apiUrl, selected = null)
        )
    }
}
