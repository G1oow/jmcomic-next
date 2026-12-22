package com.par9uet.jm.store

import android.content.Context
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.par9uet.jm.network.AppUpdateSpeedTester
import com.par9uet.jm.network.DohManager
import com.par9uet.jm.storage.AppUpdateStorage
import com.par9uet.jm.utils.APP_UPDATE_LATEST_RELEASE_API
import com.par9uet.jm.utils.APP_UPDATE_RELEASES_URL
import com.par9uet.jm.utils.AppUpdateLineProbe
import com.par9uet.jm.utils.AppUpdateMirror
import com.par9uet.jm.utils.ReleaseApkAsset
import com.par9uet.jm.utils.UNKNOWN_APP_VERSION
import com.par9uet.jm.utils.appUpdateCheckCandidates
import com.par9uet.jm.utils.applyTlsCompat
import com.par9uet.jm.utils.isUpdateAvailable
import com.par9uet.jm.utils.logError
import com.par9uet.jm.utils.normalizeVersion
import com.par9uet.jm.utils.parseAppUpdateMirrorPreference
import com.par9uet.jm.utils.rankAppUpdateMirrorsByLatency
import com.par9uet.jm.utils.selectApkAsset
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** 一次 GitHub Release 的解读结果。 */
data class AppRelease(
    val version: String,
    val name: String,
    val url: String,
    val body: String,
    val downloadUrl: String,
    val fileName: String,
) {
    val hasDownload: Boolean
        get() = downloadUrl.isNotBlank()
}

/**
 * 自动检查更新的状态。
 *
 * [release] 不为空才表示需要向用户提示；检查失败只记日志和 [errorMessage]，
 * 不打断启动流程。
 */
data class AppUpdateState(
    val checking: Boolean = false,
    val release: AppRelease? = null,
    val errorMessage: String = "",
)

/** 线路测速状态（检查更新页线路卡片展示各线路延迟）。 */
sealed class AppUpdateLineSpeedTestState {
    data object Idle : AppUpdateLineSpeedTestState()

    data object Running : AppUpdateLineSpeedTestState()

    data class Done(val probes: List<AppUpdateLineProbe>) : AppUpdateLineSpeedTestState()
}

/**
 * 应用更新检查与提示的唯一入口。
 *
 * 数据来自本 fork 的 GitHub Release（见 [APP_UPDATE_LATEST_RELEASE_API]），
 * 下载交给 [AppUpdateDownloadManager]，安装交给 utils 的 installApk。
 */
class AppUpdateManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val storage: AppUpdateStorage,
    private val dohManager: DohManager,
    private val speedTester: AppUpdateSpeedTester,
) {
    private val client = OkHttpClient.Builder()
        .dns(dohManager)
        .applyTlsCompat()
        // 镜像可能长时间无响应；短超时能更快回退到直连
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val _state = MutableStateFlow(AppUpdateState())
    val state = _state.asStateFlow()

    private val _speedTestState = MutableStateFlow<AppUpdateLineSpeedTestState>(AppUpdateLineSpeedTestState.Idle)
    val speedTestState = _speedTestState.asStateFlow()

    /** 进程内只发一次启动检查：解锁、设置加载都会让上层的 LaunchedEffect 重跑。 */
    private val launchCheckStarted = AtomicBoolean(false)

    /** 已安装版本；读不到时用 [UNKNOWN_APP_VERSION]，此时不会判为有更新。 */
    val installedVersion: String by lazy {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { UNKNOWN_APP_VERSION }
    }

    /**
     * 启动时静默检查：每次冷启动请求一次，发现新版本就提示；被「跳过此版本」的版本不再提示。
     */
    fun checkOnLaunch() {
        if (!launchCheckStarted.compareAndSet(false, true)) return
        scope.launch { check(showPrompt = true) }
    }

    /** 设置页的手动检查：不受「跳过此版本」限制。 */
    suspend fun refresh(): Result<AppRelease> {
        val result = fetchLatestRelease()
        return result
    }

    /** 关闭提示；[skipVersion] 为 true 时记住不再提示这一版。 */
    fun dismissPrompt(skipVersion: Boolean = false) {
        val release = _state.value.release
        if (skipVersion && release != null) storage.setSkippedVersion(release.version)
        _state.update { it.copy(release = null) }
    }

    private suspend fun check(showPrompt: Boolean) {
        _state.update { it.copy(checking = true) }
        fetchLatestRelease().fold(
            onSuccess = { release ->
                val newer = isUpdateAvailable(release.version, installedVersion)
                val skipped = storage.getSkippedVersion()
                val shouldPrompt = showPrompt && newer && release.hasDownload && release.version != skipped
                _state.update {
                    it.copy(
                        checking = false,
                        release = if (shouldPrompt) release else null,
                        errorMessage = "",
                    )
                }
            },
            onFailure = { error ->
                logError("AppUpdate", "检查更新失败: ${error.message}")
                _state.update {
                    it.copy(checking = false, errorMessage = error.message.orEmpty())
                }
            },
        )
    }

    /** 当前更新线路，检查与下载共用。 */
    fun currentMirrorId(): String = storage.getMirrorId()

    /** 切换线路：只影响之后发起的请求，已在下载的任务不受影响。 */
    fun setMirrorId(id: String) = storage.setMirrorId(id)

    /** 强制重测所有线路延迟（检查更新页「测速」按钮）。 */
    fun runSpeedTest() {
        if (_speedTestState.value is AppUpdateLineSpeedTestState.Running) return
        scope.launch {
            _speedTestState.value = AppUpdateLineSpeedTestState.Running
            try {
                speedTester.invalidate()
                val probes = speedTester.measureLatencies(force = true)
                _speedTestState.value = AppUpdateLineSpeedTestState.Done(probes)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                logError("AppUpdate", "线路测速失败: ${error.message}")
                _speedTestState.value = AppUpdateLineSpeedTestState.Done(emptyList())
            }
        }
    }

    private suspend fun fetchLatestRelease(): Result<AppRelease> = withContext(Dispatchers.IO) {
        try {
            Result.success(fetchLatestReleaseOrThrow())
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            Result.failure(error)
        }
    }

    private suspend fun fetchLatestReleaseOrThrow(): AppRelease {
        val selected = parseAppUpdateMirrorPreference(storage.getMirrorId())
        val ranked = if (selected == null) latencyRanking() else emptyList()
        val candidates = appUpdateCheckCandidates(APP_UPDATE_LATEST_RELEASE_API, selected, ranked)
        var lastError: Throwable? = null
        for (url in candidates) {
            try {
                return fetchReleaseFrom(url)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Throwable) {
                lastError = error
            }
        }
        throw lastError ?: IllegalStateException("检查更新失败：没有可用线路")
    }

    /** 自动模式先测各线路延迟并排序，测速结果顺带同步给线路卡片。 */
    private suspend fun latencyRanking(): List<AppUpdateMirror> {
        val probes = try {
            speedTester.measureLatencies()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Throwable) {
            logError("AppUpdate", "线路测速失败: ${error.message}")
            return emptyList()
        }
        if (_speedTestState.value is AppUpdateLineSpeedTestState.Idle && probes.isNotEmpty()) {
            _speedTestState.value = AppUpdateLineSpeedTestState.Done(probes)
        }
        return rankAppUpdateMirrorsByLatency(probes)
    }

    /** 读取单个地址的 Release 信息；镜像与直连的响应格式一致。 */
    private fun fetchReleaseFrom(url: String): AppRelease {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "jmcomic-next-android")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("更新接口返回 ${response.code}")
            }
            val body = response.body?.string() ?: error("更新接口返回空响应")
            val json = JsonParser.parseString(body).asJsonObject
            val tagName = json.stringOrEmpty("tag_name")
            val name = json.stringOrEmpty("name")
            val version = normalizeVersion(tagName.ifBlank { name })
            if (version.isBlank()) error("未读取到 Release 版本号")
            val asset = selectApkAsset(json.releaseAssets(), version)
            return AppRelease(
                version = version,
                name = name,
                url = json.stringOrEmpty("html_url").ifBlank { "$APP_UPDATE_RELEASES_URL/tag/$tagName" },
                body = json.stringOrEmpty("body"),
                downloadUrl = asset?.downloadUrl.orEmpty(),
                fileName = asset?.name.orEmpty(),
            )
        }
    }
}

private fun JsonObject.stringOrEmpty(key: String): String =
    get(key)?.takeIf { !it.isJsonNull }?.asString.orEmpty()

private fun JsonObject.releaseAssets(): List<ReleaseApkAsset> {
    val array: JsonArray = getAsJsonArray("assets") ?: return emptyList()
    return array.mapNotNull { element ->
        val asset = element.asJsonObject
        val name = asset.stringOrEmpty("name")
        val url = asset.stringOrEmpty("browser_download_url")
        if (name.isBlank() || url.isBlank()) null else ReleaseApkAsset(name, url)
    }
}
