package com.par9uet.jm.repository.impl

import android.os.Build
import com.par9uet.jm.network.DohManager
import com.par9uet.jm.retrofit.embeddedApiToken
import com.par9uet.jm.storage.CookieStorage
import com.par9uet.jm.storage.FastDomainStorage
import com.par9uet.jm.utils.applyTlsCompat
import com.par9uet.jm.utils.log
import com.par9uet.jm.utils.logError
import io.github.jukomu.jmcomic.api.enums.ClientType
import io.github.jukomu.jmcomic.core.client.impl.JmApiClient
import io.github.jukomu.jmcomic.core.config.JmConfiguration
import io.github.jukomu.jmcomic.core.constant.JmConstants
import io.github.jukomu.jmcomic.core.net.OkHttpBuilder
import io.github.jukomu.jmcomic.core.net.provider.JmDomainManager
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.Dispatcher
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * 共享内置 API 客户端管理器。
 * 确保 UserRepositoryImpl 和 ComicRepositoryImpl 使用同一个 JmApiClient 实例，
 * 这样 login() 设置的 loggedInUserName 和内部 Cookie 状态可以被所有 Repository 共享。
 * 解决内置 API 模式下 POST 请求（如创建收藏夹）返回 401 "請先登入會員" 的问题。
 *
 * Android 6 uses verified bootstrap domains immediately, then updates domains in
 * a daemon thread. Startup never waits for the library's background probe to finish.
 */
class EmbeddedClientManager(
    private val cookieStorage: CookieStorage,
    private val dohManager: DohManager,
    private val fastDomainStorage: FastDomainStorage,
) {
    /** 冷启动初始种子与兜底域名（避免依赖库内已失效的旧默认域名）。 */
    private val bootstrapApiDomains = listOf(
        "www.cdnutc.cc",
        "www.cdnutc.club",
        "www.cdngwc.net",
        "www.cdngwc.club",
    )
    // The Java API executes getFavorites synchronously. Bind its missing sort
    // parameter to that request thread, not shared state changed by preloading.
    private val favoriteOrder = ThreadLocal<String>()
    @Volatile
    private var client: JmApiClient? = null

    @Volatile
    private var managedDomainManager: JmDomainManager? = null

    @Volatile
    private var directApiHttpClient: OkHttpClient? = null

    private val cookieSyncLock = Any()

    @Volatile
    private var syncedCookieFingerprint: String? = null

    fun getClient(): JmApiClient {
        val current = client ?: synchronized(this) {
            client ?: createClient().also { client = it }
        }
        syncCookiesFromStorageIfChanged(current)
        return current
    }

    /**
     * 登录成功后把内置客户端当前 Cookie 写回持久化，供下次启动和章节直连复用。
     */
    fun syncCookiesFromClient() {
        val jmClient = client ?: return
        synchronized(cookieSyncLock) {
            val cookies = jmClient.getCookies()
            cookieStorage.set(cookies)
            syncedCookieFingerprint = cookieFingerprint(cookies)
        }
    }

    /**
     * 退出登录：先尝试远端注销，再确保清空客户端会话与本地 Cookie。
     * 远端失败不阻断本地清理。
     */
    fun logout() {
        val jmClient = client
        try {
            if (jmClient != null) {
                try {
                    jmClient.logout()
                } catch (error: Exception) {
                    logError("EmbeddedClientManager", "远端注销失败：${error.message}")
                }
            }
        } finally {
            try {
                jmClient?.setCookies(emptyList())
            } catch (error: Exception) {
                logError("EmbeddedClientManager", "清理内置会话失败：${error.message}")
            }
            synchronized(cookieSyncLock) {
                cookieStorage.remove()
                syncedCookieFingerprint = cookieFingerprint(emptyList())
            }
        }
    }

    private fun syncCookiesFromStorageIfChanged(jmClient: JmApiClient) {
        val stored = cookieStorage.get()
        val fingerprint = cookieFingerprint(stored)
        synchronized(cookieSyncLock) {
            if (fingerprint == syncedCookieFingerprint) return
            jmClient.setCookies(stored)
            syncedCookieFingerprint = fingerprint
        }
    }

    /**
     * 获取当前内置 API 候选域名列表（包含动态拉取结果与内置兜底域名）。
     */
    fun getEmbeddedDomains(): List<String> {
        getClient()
        val current = managedDomainManager?.getDomains()?.toList().orEmpty()
        return mergeDomainCandidates(
            preferred = fastDomainStorage.get(),
            primary = current,
            fallback = if (current.isEmpty()) defaultFallbackDomains() else emptyList(),
        )
    }

    /**
     * 返回当前优先使用的内置 API 域名。
     */
    fun getPreferredDomain(): String? {
        getClient()
        return fastDomainStorage.get()?.takeIf { it.isNotBlank() }
            ?: managedDomainManager?.getDomains()?.firstOrNull()
    }

    /**
     * 手动切换首选内置 API 域名并立即生效（同时重置各域名失败计数）。
     */
    fun selectPreferredDomain(domain: String) {
        val normalized = normalizeDomainHost(domain) ?: return
        getClient()
        val dm = managedDomainManager ?: return
        val current = dm.getDomains().toList()
        val merged = mergeDomainCandidates(
            preferred = normalized,
            primary = current,
            fallback = if (current.isEmpty()) defaultFallbackDomains() else emptyList(),
        )
        dm.updateDomains(merged)
        dm.setInitialized(true)
        fastDomainStorage.set(normalized)
        log("EmbeddedClientManager: 手动切换内置 API 优先线路 -> $normalized")
    }

    /**
     * 主动从官方域名分发源刷新内置 API 域名列表。
     */
    fun refreshDomains(): List<String> {
        val jmClient = getClient()
        val dm = managedDomainManager
        try {
            jmClient.updateDomains()
        } catch (error: Exception) {
            logError("EmbeddedClientManager", "刷新内置 API 域名列表失败：${error.message}")
        } catch (error: LinkageError) {
            logError("EmbeddedClientManager", "刷新内置 API 域名列表兼容回退：${error.message}")
        } finally {
            dm?.setInitialized(true)
        }
        val refreshed = dm?.getDomains()?.toList().orEmpty()
        val cached = fastDomainStorage.get()
        // 若旧缓存域名仍在最新动态列表中则保留置顶，否则清理旧缓存以免继续黏滞到下线节点。
        if (cached != null && refreshed.isNotEmpty() && cached !in refreshed) {
            fastDomainStorage.remove()
        }
        return getEmbeddedDomains()
    }

    /**
     * 直接请求内置 API `/chapter?id=<chapterId>` 获取章节图片列表，
     * 不经过 `JmApiClient.getPhoto()` 中易返回 404 的 `/chapter_view_template` 二次请求。
     * 遇到 404/5xx/网络异常会自动标记坏节点并尝试下一条内置 API 域名。
     */
    fun fetchChapterPhotoDirect(chapterId: String): EmbeddedChapterParseResult {
        val jmClient = getClient()
        val httpClient = directApiHttpClient ?: return EmbeddedChapterParseResult.Failure("内置客户端尚未初始化")
        val dm = managedDomainManager
        val candidates = getEmbeddedDomains()
        if (candidates.isEmpty()) {
            return EmbeddedChapterParseResult.Failure("没有可用的内置 API 线路")
        }
        val cookieHeader = formatCookieHeader(
            selectChapterRequestCookies(jmClient.getCookies(), cookieStorage.get())
        )

        var lastFailure = "未能从内置 API 获取章节数据"
        for (domain in candidates) {
            val timestamp = (System.currentTimeMillis() / 1000L).toString()
            val (token, tokenParam) = embeddedApiToken(timestamp, "GET")
            val url = HttpUrl.Builder()
                .scheme("https")
                .host(domain)
                .addPathSegment("chapter")
                .addQueryParameter("id", chapterId)
                .build()
            val requestBuilder = Request.Builder()
                .url(url)
                .get()
                .header(JmConstants.APP_HEADER_TOKEN, token)
                .header(JmConstants.APP_HEADER_TOKEN_PARAM, tokenParam)
                .header("User-Agent", EMBEDDED_USER_AGENT)
            if (cookieHeader.isNotEmpty()) {
                requestBuilder.header("Cookie", cookieHeader)
            }
            try {
                httpClient.newCall(requestBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        dm?.reportFailure(domain)
                        lastFailure = "线路 $domain 返回 HTTP ${response.code}"
                        logError("EmbeddedClientManager", "直连 /chapter 失败：$lastFailure")
                        return@use
                    }
                    val body = response.body?.string().orEmpty()
                    when (val parsed = parseEmbeddedChapterResponse(body, timestamp)) {
                        is EmbeddedChapterParseResult.Success -> {
                            dm?.reportSuccess(domain)
                            fastDomainStorage.set(domain)
                            return parsed
                        }
                        is EmbeddedChapterParseResult.NotFound -> {
                            // 章节本身确实不存在时不继续无意义切换所有域名。
                            dm?.reportSuccess(domain)
                            return parsed
                        }
                        is EmbeddedChapterParseResult.Failure -> {
                            dm?.reportFailure(domain)
                            lastFailure = "线路 $domain ${parsed.reason}"
                            logError("EmbeddedClientManager", "直连 /chapter 解析失败：$lastFailure")
                        }
                    }
                }
            } catch (error: Exception) {
                dm?.reportFailure(domain)
                lastFailure = "线路 $domain 连接失败：${error.message ?: "网络异常"}"
                logError("EmbeddedClientManager", "直连 /chapter 异常：$lastFailure")
            }
        }
        return EmbeddedChapterParseResult.Failure(lastFailure)
    }
    fun <T> withFavoriteOrder(order: String, block: () -> T): T {
        val previous = favoriteOrder.get()
        favoriteOrder.set(order)
        return try {
            block()
        } finally {
            if (previous == null) favoriteOrder.remove() else favoriteOrder.set(previous)
        }
    }

    private fun createClient(): JmApiClient {
        val legacyAndroid = Build.VERSION.SDK_INT <= Build.VERSION_CODES.M
        val cachedDomain = if (legacyAndroid) null else fastDomainStorage.get()
        val configBuilder = JmConfiguration.Builder()
            .clientType(ClientType.API)
            .timeout(Duration.ofSeconds(12))
            .imageTimeout(Duration.ofSeconds(60))
            .downloadThreadPoolSize(2)
            .domainProbeTimeoutMs(DOMAIN_PROBE_TIMEOUT_MS)
            // 库内 DEFAULT_API_DOMAINS（cdnaspa / cdnplaystation6）大多已失效，
            // 所有版本都先使用已验证可用的初始种子，随后由后台动态刷新覆盖。
            .apiDomains(bootstrapApiDomains)
        val config = configBuilder.build()
        val context = OkHttpBuilder.build(config)
        val domainManager = context.domainManager
        managedDomainManager = domainManager
        directApiHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .dns(dohManager)
            .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
            .applyTlsCompat()
            .build()

        if (cachedDomain != null) {
            // 上次探测出的最快域名排首位，库的默认线路继续作为兜底
            domainManager.updateDomains(preferDomain(domainManager.getDomains(), cachedDomain))
            // 直接放行首批请求，不等启动期的串行探测
            domainManager.setInitialized(true)
        }
        val configuredClient = context.client.newBuilder()
            .dns(dohManager)
            .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
            .dispatcher(Dispatcher().apply {
                // 收藏详情标签按批并发请求；将同主机上限与批量规模对齐，
                // 避免默认 5 个连接把并发请求额外排队。
                maxRequests = 16
                maxRequestsPerHost = 8
            })
            .applyTlsCompat()
            .addInterceptor { chain ->
                val original = chain.request()
                val requestBuilder = original.newBuilder()
                if (original.method == "GET" && original.url.encodedPath.endsWith("/favorite")) {
                    requestBuilder.url(
                        original.url.newBuilder()
                            .setQueryParameter("o", favoriteOrder.get() ?: "mr")
                            .build()
                    )
                }
                val request = requestBuilder.build()
                val response = chain.proceed(request)
                // 部分失效或被劫持的大陆节点会对 API 端点返回 HTTP 404，
                // 但库内 RetryAndDomainRedirectInterceptor 不对 404 标记失败；
                // 这里主动降权该域名，避免后续请求持续黏滞到坏线路。
                if (response.code == 404 && request.url.host in domainManager.getDomains()) {
                    domainManager.reportFailure(request.url.host)
                }
                response
            }
            .build()
        val jmClient = JmApiClient(config, configuredClient, context.cookieManager, domainManager)
        // v2.0.0 客户端自行托管 JWT/AVS 会话，启动时先把持久化 Cookie 导入，
        // 让旧 AVS Cookie 和后续自动登录都能接上已有会话。
        val storedCookies = cookieStorage.get()
        if (storedCookies.isNotEmpty()) {
            jmClient.setCookies(storedCookies)
        }
        synchronized(cookieSyncLock) {
            syncedCookieFingerprint = cookieFingerprint(storedCookies)
        }
        // v1.1.12 起初始化不再由构造函数触发，必须显式启动，否则 getBestDomain() 会一直阻塞。
        // 有缓存域名时先让首批请求跑起来，把串行探测挪到后台，避免启动期被整体阻塞。
        if (cachedDomain == null) {
            rememberBestDomain(jmClient, domainManager)
        } else {
            startDelayedDomainProbe(jmClient, domainManager)
        }

        if (legacyAndroid) {
            domainManager.setInitialized(true)
            Thread({
                try {
                    jmClient.updateDomains()
                } catch (error: Exception) {
                    log("EmbeddedClientManager: 域名更新失败，保留启动线路：${error.message}")
                } catch (error: LinkageError) {
                    log("EmbeddedClientManager: 旧版系统域名更新兼容回退：${error.message}")
                } finally {
                    domainManager.setInitialized(true)
                }
            }, "embedded-legacy-domain-update").apply {
                isDaemon = true
                start()
            }
        }

        return jmClient
    }

    private fun preferDomain(domains: List<String>, preferred: String): List<String> =
        listOf(preferred) + domains.filter { it != preferred }
    private fun defaultFallbackDomains(): List<String> = bootstrapApiDomains

    // 跑库的完整初始化（拉域名列表 + 串行探测），完成后把最快域名记下来
    private fun rememberBestDomain(jmClient: JmApiClient, domainManager: JmDomainManager) {
        try {
            jmClient.initializeAsync().whenComplete { _, error ->
                if (error != null) return@whenComplete
                try {
                    val best = domainManager.getBestDomain()
                    if (!best.isNullOrBlank()) {
                        // 探测会整体替换域名列表，这里把最优线路重新置顶，
                        // 否则后续请求会落到探测结果原本的顺序上
                        domainManager.updateDomains(preferDomain(domainManager.getDomains(), best))
                        fastDomainStorage.set(best)
                    }
                } catch (_: Exception) {
                    // 探测后仍取不到域名时保留原缓存
                }
            }
        } catch (error: Exception) {
            log("EmbeddedClientManager: 后台域名探测失败：${error.message}")
        }
    }

    // 缓存域名先服务首批请求，稍后再探测：冷启动不必等探测，同时把下次启动要用的最快域名刷出来。
    private fun startDelayedDomainProbe(jmClient: JmApiClient, domainManager: JmDomainManager) {
        Thread({
            try {
                Thread.sleep(DOMAIN_PROBE_DELAY_MS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return@Thread
            }
            rememberBestDomain(jmClient, domainManager)
        }, "embedded-domain-probe").apply {
            isDaemon = true
            start()
        }
    }

    private companion object {
        // 大陆直连 TLS 建连耗时常超过 1.5s，放宽探针超时避免把可用节点误标为死节点。
        const val DOMAIN_PROBE_TIMEOUT_MS = 3_500L
        // 等首批请求走完后尽快刷新域名列表，降低失效缓存域名的滞留时间。
        const val DOMAIN_PROBE_DELAY_MS = 5_000L
        const val EMBEDDED_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 9; V1938CT Build/PQ3A.190705.11211812; wv) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/91.0.4472.114 Safari/537.36"
    }
}

internal fun normalizeDomainHost(raw: String): String? {
    val cleaned = raw.trim()
        .removePrefix("https://")
        .removePrefix("http://")
        .substringBefore('/')
        .trim()
    return cleaned.takeIf { it.isNotBlank() }
}

internal fun mergeDomainCandidates(
    preferred: String?,
    primary: List<String>,
    fallback: List<String>,
): List<String> {
    val result = LinkedHashSet<String>()
    preferred?.let(::normalizeDomainHost)?.let(result::add)
    primary.mapNotNull(::normalizeDomainHost).forEach(result::add)
    fallback.mapNotNull(::normalizeDomainHost).forEach(result::add)
    return result.toList()
}

internal fun cookieFingerprint(cookies: List<Cookie>): String =
    cookies.asSequence()
        .map { "${it.domain}\u0000${it.path}\u0000${it.name}\u0000${it.value}" }
        .distinct()
        .sorted()
        .joinToString("\u0001")

internal fun selectChapterRequestCookies(
    clientCookies: List<Cookie>,
    storedCookies: List<Cookie>,
): List<Cookie> = clientCookies.ifEmpty { storedCookies }

internal fun formatCookieHeader(cookies: List<Cookie>): String =
    cookies.joinToString("; ") { "${it.name}=${it.value}" }
