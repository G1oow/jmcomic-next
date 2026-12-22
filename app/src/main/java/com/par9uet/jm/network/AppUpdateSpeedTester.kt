package com.par9uet.jm.network

import com.par9uet.jm.utils.APP_UPDATE_MIRRORS
import com.par9uet.jm.utils.APP_UPDATE_PROBE_URL
import com.par9uet.jm.utils.AppUpdateLineProbe
import com.par9uet.jm.utils.AppUpdateMirror
import com.par9uet.jm.utils.applyTlsCompat
import com.par9uet.jm.utils.log
import com.par9uet.jm.utils.wrapWithMirror
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 更新线路测速：延迟探针（检查更新排序）与吞吐探针（下载 APK 排序）+ 内存缓存。
 *
 * 延迟探针打 raw.githubusercontent.com 并带 Range: bytes=0-0：
 * - 不消耗 GitHub API 匿名限额（直连 api.github.com 的探测会计入 60 次/小时/IP）；
 * - 用 GET 而不是 HEAD，部分镜像对 HEAD 返回 502、对 Range GET 返回 206。
 */
class AppUpdateSpeedTester(
    dohManager: DohManager,
) {
    private val latencyClient: OkHttpClient = OkHttpClient.Builder()
        .dns(dohManager)
        .applyTlsCompat()
        .connectTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .writeTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .callTimeout(PROBE_TIMEOUT_MS + 500L, TimeUnit.MILLISECONDS)
        .build()

    private val throughputClient: OkHttpClient = OkHttpClient.Builder()
        .dns(dohManager)
        .applyTlsCompat()
        .connectTimeout(THROUGHPUT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(THROUGHPUT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .writeTimeout(THROUGHPUT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .build()

    @Volatile
    private var latencyCache: List<AppUpdateLineProbe> = emptyList()

    @Volatile
    private var latencyCachedAt: Long = 0L

    @Volatile
    private var throughputCache: Map<String, List<AppUpdateLineProbe>> = emptyMap()

    @Volatile
    private var throughputCachedAt: Long = 0L

    /** 清空缓存，供线路卡片「测速」强制刷新。 */
    fun invalidate() {
        latencyCache = emptyList()
        latencyCachedAt = 0L
        throughputCache = emptyMap()
        throughputCachedAt = 0L
    }

    suspend fun measureLatencies(force: Boolean = false): List<AppUpdateLineProbe> {
        val now = System.currentTimeMillis()
        if (!force && latencyCache.isNotEmpty() && now - latencyCachedAt < CACHE_TTL_MS) {
            return latencyCache
        }
        val probes = coroutineScope {
            APP_UPDATE_MIRRORS.map { mirror ->
                async(Dispatchers.IO) { probeLatency(mirror) }
            }.awaitAll()
        }
        latencyCache = probes
        latencyCachedAt = System.currentTimeMillis()
        log(TAG, "latency probes: " + probes.joinToString { "${it.mirror.id}=${it.latencyMs}" })
        return probes
    }

    suspend fun measureThroughputs(assetUrl: String, force: Boolean = false): List<AppUpdateLineProbe> {
        val now = System.currentTimeMillis()
        val cached = throughputCache[assetUrl]
        if (!force && cached != null && now - throughputCachedAt < CACHE_TTL_MS) return cached
        val probes = coroutineScope {
            APP_UPDATE_MIRRORS.map { mirror ->
                async(Dispatchers.IO) { probeThroughput(mirror, assetUrl) }
            }.awaitAll()
        }
        throughputCache = throughputCache + (assetUrl to probes)
        throughputCachedAt = System.currentTimeMillis()
        log(TAG, "throughput probes: " + probes.joinToString { "${it.mirror.id}=${it.throughputBps}" })
        return probes
    }

    /** 探针失败映射为该项为 null，由排名逻辑把线路排到链尾。 */
    private fun probeLatency(mirror: AppUpdateMirror): AppUpdateLineProbe {
        val url = wrapWithMirror(APP_UPDATE_PROBE_URL, mirror)
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Range", "bytes=0-0")
                .get()
                .build()
            val startedAt = System.currentTimeMillis()
            latencyClient.newCall(request).execute().use { response ->
                val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                if (response.code == 206 || response.isSuccessful) {
                    AppUpdateLineProbe(mirror, latencyMs = elapsed)
                } else {
                    AppUpdateLineProbe(mirror)
                }
            }
        } catch (error: Exception) {
            AppUpdateLineProbe(mirror)
        }
    }

    private fun probeThroughput(mirror: AppUpdateMirror, assetUrl: String): AppUpdateLineProbe {
        val url = wrapWithMirror(assetUrl, mirror)
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Range", "bytes=0-${THROUGHPUT_BUDGET_BYTES - 1}")
                .get()
                .build()
            throughputClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use AppUpdateLineProbe(mirror)
                val body = response.body ?: return@use AppUpdateLineProbe(mirror)
                val startedAt = System.currentTimeMillis()
                var read = 0L
                body.byteStream().use { input ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (read < THROUGHPUT_BUDGET_BYTES) {
                        if (System.currentTimeMillis() - startedAt >= THROUGHPUT_TIMEOUT_MS) break
                        val want = minOf(buffer.size.toLong(), THROUGHPUT_BUDGET_BYTES - read).toInt()
                        val count = input.read(buffer, 0, want)
                        if (count < 0) break
                        read += count
                    }
                }
                val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                val throughput = if (read > 0L) read * 1000L / elapsed else null
                AppUpdateLineProbe(mirror, throughputBps = throughput)
            }
        } catch (error: Exception) {
            AppUpdateLineProbe(mirror)
        }
    }

    private companion object {
        const val TAG = "AppUpdateSpeedTester"
        const val USER_AGENT = "jmcomic-next-android"
        const val BUFFER_SIZE = 8 * 1024
        const val PROBE_TIMEOUT_MS = 2500L
        const val THROUGHPUT_TIMEOUT_MS = 5000L
        const val THROUGHPUT_BUDGET_BYTES = 256L * 1024L
        const val CACHE_TTL_MS = 10L * 60 * 1000
    }
}
