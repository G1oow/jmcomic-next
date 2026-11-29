package com.par9uet.jm.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class RouteLatencyProberTest {

    @Test
    fun classifiesLatencyTiersByThresholds() {
        assertEquals(RouteLatencyTier.FAST, classifyLatencyTier(RouteProbeResult(elapsedMs = 120L)))
        assertEquals(RouteLatencyTier.NORMAL, classifyLatencyTier(RouteProbeResult(elapsedMs = 350L)))
        assertEquals(RouteLatencyTier.NORMAL, classifyLatencyTier(RouteProbeResult(elapsedMs = 999L)))
        assertEquals(RouteLatencyTier.SLOW, classifyLatencyTier(RouteProbeResult(elapsedMs = 1_000L)))
        assertEquals(RouteLatencyTier.FAILED, classifyLatencyTier(RouteProbeResult(httpCode = 404, error = "HTTP 404")))
    }

    @Test
    fun formatsProbeBadgeForAllStates() {
        assertEquals("检测中...", formatRouteProbeBadge(RouteProbeResult(isTesting = true)))
        assertEquals("88 ms", formatRouteProbeBadge(RouteProbeResult(elapsedMs = 88L, httpCode = 200)))
        assertEquals("HTTP 404", formatRouteProbeBadge(RouteProbeResult(httpCode = 404, error = "HTTP 404")))
        assertEquals("HTTP 502", formatRouteProbeBadge(RouteProbeResult(httpCode = 502)))
        assertEquals("不可用", formatRouteProbeBadge(RouteProbeResult()))
    }

    @Test
    fun selectsFastestReachableRouteAndIgnoresFailedNodes() {
        val candidates = listOf("a.example.com", "b.example.com", "c.example.com")
        val results = mapOf(
            routeProbeKey(RouteGroup.EMBEDDED_API, "a.example.com") to RouteProbeResult(httpCode = 404, error = "HTTP 404"),
            routeProbeKey(RouteGroup.EMBEDDED_API, "b.example.com") to RouteProbeResult(elapsedMs = 420L, httpCode = 200),
            routeProbeKey(RouteGroup.EMBEDDED_API, "c.example.com") to RouteProbeResult(elapsedMs = 180L, httpCode = 200),
        )

        assertEquals(
            "c.example.com",
            selectFastestReachableRoute(candidates, results, RouteGroup.EMBEDDED_API),
        )

        val allFailed = mapOf(
            routeProbeKey(RouteGroup.EMBEDDED_API, "a.example.com") to RouteProbeResult(error = "连接超时"),
        )
        assertNull(selectFastestReachableRoute(candidates, allFailed, RouteGroup.EMBEDDED_API))
    }

    @Test
    fun formatsCommonNetworkExceptionsInChinese() {
        assertEquals("连接超时", formatProbeException(SocketTimeoutException("timeout")))
        assertEquals("DNS 解析失败", formatProbeException(UnknownHostException("host")))
    }
}
