package com.par9uet.jm.network

import com.par9uet.jm.repository.impl.isValidEmbeddedSettingResponse
import com.par9uet.jm.repository.impl.normalizeDomainHost
import com.par9uet.jm.retrofit.API_TOKEN_HASH
import com.par9uet.jm.retrofit.API_TS
import com.par9uet.jm.retrofit.APP_API_VERSION
import com.par9uet.jm.utils.applyTlsCompat
import io.github.jukomu.jmcomic.core.constant.JmConstants
import io.github.jukomu.jmcomic.core.crypto.JmCryptoTool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

enum class RouteGroup {
    EMBEDDED_API,
    NETWORK_API,
    IMAGE_CDN,
}

enum class RouteLatencyTier {
    FAST,
    NORMAL,
    SLOW,
    FAILED,
}

data class RouteProbeResult(
    val elapsedMs: Long? = null,
    val httpCode: Int? = null,
    val error: String = "",
    val isTesting: Boolean = false,
) {
    val isReachable: Boolean
        get() = elapsedMs != null && error.isBlank()
}

internal fun routeProbeKey(group: RouteGroup, target: String): String = "${group.name}:$target"

internal fun classifyLatencyTier(result: RouteProbeResult): RouteLatencyTier {
    if (!result.isReachable) return RouteLatencyTier.FAILED
    val ms = result.elapsedMs ?: return RouteLatencyTier.FAILED
    return when {
        ms < 350L -> RouteLatencyTier.FAST
        ms < 1_000L -> RouteLatencyTier.NORMAL
        else -> RouteLatencyTier.SLOW
    }
}

internal fun formatRouteProbeBadge(result: RouteProbeResult): String {
    if (result.isTesting) return "检测中..."
    if (result.isReachable) return "${result.elapsedMs} ms"
    return result.error.ifBlank {
        result.httpCode?.let { "HTTP $it" } ?: "不可用"
    }
}

internal fun selectFastestReachableRoute(
    candidates: List<String>,
    results: Map<String, RouteProbeResult>,
    group: RouteGroup,
): String? = candidates
    .mapNotNull { candidate ->
        val result = results[routeProbeKey(group, candidate)]
        val elapsed = result?.takeIf { it.isReachable }?.elapsedMs ?: return@mapNotNull null
        candidate to elapsed
    }
    .minByOrNull { it.second }
    ?.first

internal fun formatProbeException(error: Throwable): String = when (error) {
    is SocketTimeoutException -> "连接超时"
    is UnknownHostException -> "DNS 解析失败"
    is ConnectException -> "连接被拒绝"
    is SSLException -> "TLS 握手失败"
    else -> error.message?.takeIf { it.isNotBlank() }?.take(32) ?: "连接失败"
}

/**
 * 线路延迟检测器：统一使用应用 DoH 与 TLS 兼容配置对内置 API、网络 API 和图片 CDN 执行真实连通性测速。
 */
class RouteLatencyProber(
    dohManager: DohManager,
) {
    private val probeClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .dns(dohManager)
        .applyTlsCompat()
        .build()

    suspend fun probe(group: RouteGroup, target: String): RouteProbeResult = when (group) {
        RouteGroup.EMBEDDED_API -> probeEmbeddedApi(target)
        RouteGroup.NETWORK_API -> probeNetworkApi(target)
        RouteGroup.IMAGE_CDN -> probeImageCdn(target)
    }

    suspend fun probeEmbeddedApi(domain: String): RouteProbeResult = withContext(Dispatchers.IO) {
        val host = normalizeDomainHost(domain)
            ?: return@withContext RouteProbeResult(error = "无效域名")
        val timestamp = (System.currentTimeMillis() / 1000L).toString()
        val token = JmCryptoTool.md5Hex(timestamp + JmConstants.APP_TOKEN_SECRET)
        val tokenParam = "$timestamp,${APP_API_VERSION}"
        val url = HttpUrl.Builder()
            .scheme("https")
            .host(host)
            .addPathSegment("setting")
            .build()
        val request = Request.Builder()
            .url(url)
            .get()
            .header(JmConstants.APP_HEADER_TOKEN, token)
            .header(JmConstants.APP_HEADER_TOKEN_PARAM, tokenParam)
            .header("User-Agent", PROBE_USER_AGENT)
            .build()
        executeApiProbe(request)
    }

    suspend fun probeNetworkApi(baseUrl: String): RouteProbeResult = withContext(Dispatchers.IO) {
        val normalized = baseUrl.trim().let {
            if (it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)) {
                it
            } else {
                "https://$it"
            }
        }
        val parsed = normalized.toHttpUrlOrNull()
            ?: return@withContext RouteProbeResult(error = "地址格式无效")
        val url = parsed.newBuilder()
            .encodedPath("/setting")
            .build()
        val request = Request.Builder()
            .url(url)
            .get()
            .header("token", API_TOKEN_HASH)
            .header("tokenparam", "$API_TS,$APP_API_VERSION")
            .header("User-Agent", PROBE_USER_AGENT)
            .build()
        executeApiProbe(request)
    }

    suspend fun probeImageCdn(host: String): RouteProbeResult = withContext(Dispatchers.IO) {
        val normalizedHost = normalizeDomainHost(host)
            ?: return@withContext RouteProbeResult(error = "无效域名")
        val url = HttpUrl.Builder()
            .scheme("https")
            .host(normalizedHost)
            .build()
        val request = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", PROBE_USER_AGENT)
            .header("Referer", "https://18comic.vip")
            .build()
        val startedAt = System.nanoTime()
        runCatching {
            probeClient.newCall(request).execute().use { response ->
                val elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt).coerceAtLeast(1L)
                // CDN 根节点通常返回 200/301/302/403/404，只要未出现 5xx 即代表边缘节点和 TLS 可达。
                if (response.code in 200..499) {
                    RouteProbeResult(elapsedMs = elapsed, httpCode = response.code)
                } else {
                    RouteProbeResult(httpCode = response.code, error = "HTTP ${response.code}")
                }
            }
        }.getOrElse { error ->
            RouteProbeResult(error = formatProbeException(error))
        }
    }

    private fun executeApiProbe(request: Request): RouteProbeResult {
        val startedAt = System.nanoTime()
        return runCatching {
            probeClient.newCall(request).execute().use { response ->
                val elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt).coerceAtLeast(1L)
                if (!response.isSuccessful) {
                    return@use RouteProbeResult(
                        httpCode = response.code,
                        error = "HTTP ${response.code}",
                    )
                }
                val body = response.body?.string().orEmpty()
                if (!isValidEmbeddedSettingResponse(body)) {
                    return@use RouteProbeResult(
                        httpCode = response.code,
                        error = "非有效 API 响应",
                    )
                }
                RouteProbeResult(elapsedMs = elapsed, httpCode = response.code)
            }
        }.getOrElse { error ->
            RouteProbeResult(error = formatProbeException(error))
        }
    }

    private companion object {
        const val PROBE_TIMEOUT_SECONDS = 5L
        const val PROBE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 9; V1938CT Build/PQ3A.190705.11211812; wv) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/91.0.4472.114 Safari/537.36"
    }
}
