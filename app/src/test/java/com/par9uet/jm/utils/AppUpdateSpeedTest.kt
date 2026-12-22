package com.par9uet.jm.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateSpeedTest {
    private val edgeone = findAppUpdateMirror(APP_UPDATE_MIRROR_EDGEONE)
    private val ghProxy = findAppUpdateMirror(APP_UPDATE_MIRROR_GH_PROXY)
    private val wget = findAppUpdateMirror(APP_UPDATE_MIRROR_WGET)
    private val direct = findAppUpdateMirror(APP_UPDATE_MIRROR_DIRECT)

    @Test
    fun ranksReachableMirrorsByLatencyAscendingAndSkipsUnreachable() {
        val probes = listOf(
            AppUpdateLineProbe(edgeone, latencyMs = 900),
            AppUpdateLineProbe(ghProxy, latencyMs = null),
            AppUpdateLineProbe(wget, latencyMs = 120),
            AppUpdateLineProbe(direct, latencyMs = 400),
        )

        assertEquals(listOf(wget, direct, edgeone), rankAppUpdateMirrorsByLatency(probes))
    }

    @Test
    fun ranksReachableMirrorsByThroughputDescendingAndSkipsUnreachable() {
        val probes = listOf(
            AppUpdateLineProbe(edgeone, throughputBps = 80_000),
            AppUpdateLineProbe(ghProxy, throughputBps = 700_000),
            AppUpdateLineProbe(wget, throughputBps = null),
            AppUpdateLineProbe(direct, throughputBps = 300_000),
        )

        assertEquals(listOf(ghProxy, direct, edgeone), rankAppUpdateMirrorsByThroughput(probes))
    }

    @Test
    fun returnsEmptyRankingWhenNoLineReachable() {
        val probes = listOf(AppUpdateLineProbe(edgeone), AppUpdateLineProbe(direct))

        assertTrue(rankAppUpdateMirrorsByLatency(probes).isEmpty())
        assertTrue(rankAppUpdateMirrorsByThroughput(probes).isEmpty())
    }
}
