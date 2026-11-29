package com.par9uet.jm.utils

/**
 * 应用更新检查的来源：本 fork 的 GitHub Release。
 *
 * 更新包由 `.github/workflows/android-release.yml` 以 `v{VERSION_NAME}` 标签自动发布，
 * 这里的仓库地址必须和 workflow 的发布目标保持一致，否则检查更新会读不到自己的版本。
 */
const val APP_UPDATE_REPO_OWNER = "G1oow"
const val APP_UPDATE_REPO_NAME = "jmcomic-next"
const val APP_UPDATE_REPO_URL = "https://github.com/$APP_UPDATE_REPO_OWNER/$APP_UPDATE_REPO_NAME"
const val APP_UPDATE_RELEASES_URL = "$APP_UPDATE_REPO_URL/releases"
const val APP_UPDATE_LATEST_RELEASE_API =
    "https://api.github.com/repos/$APP_UPDATE_REPO_OWNER/$APP_UPDATE_REPO_NAME/releases/latest"

/**
 * 更新检查与下载的镜像线路。
 *
 * 前缀为空表示直连 GitHub；其余按「镜像前缀 + 原始 URL」拼接，
 * 例如 `https://wget.la/https://github.com/.../x.apk`。
 * 默认走镜像：GitHub 直连在部分网络下不可达。
 */
data class AppUpdateMirror(
    val id: String,
    val label: String,
    val prefix: String,
    /** 是否支持代理 `api.github.com`；只代理下载的镜像设为 false。 */
    val supportsApi: Boolean = true,
)

const val APP_UPDATE_MIRROR_GH_PROXY = "gh-proxy"
const val APP_UPDATE_MIRROR_EDGEONE = "edgeone"
const val APP_UPDATE_MIRROR_WGET = "wget"
const val APP_UPDATE_MIRROR_DIRECT = "direct"

val APP_UPDATE_MIRRORS: List<AppUpdateMirror> = listOf(
    AppUpdateMirror(APP_UPDATE_MIRROR_EDGEONE, "edgeone.gh-proxy.org", "https://edgeone.gh-proxy.org/"),
    AppUpdateMirror(APP_UPDATE_MIRROR_GH_PROXY, "hk.gh-proxy.org", "https://hk.gh-proxy.org/"),
    AppUpdateMirror(APP_UPDATE_MIRROR_WGET, "wget.la", "https://wget.la/", supportsApi = false),
    AppUpdateMirror(APP_UPDATE_MIRROR_DIRECT, "直连 GitHub", ""),
)

/** 默认线路：第一个镜像。用户切换后由 AppUpdateStorage 记住。 */
const val DEFAULT_APP_UPDATE_MIRROR_ID = APP_UPDATE_MIRROR_EDGEONE

/** 旧配置、空值或未知 id 都回退到默认线路。 */
fun findAppUpdateMirror(id: String): AppUpdateMirror =
    APP_UPDATE_MIRRORS.firstOrNull { it.id == id } ?: APP_UPDATE_MIRRORS.first()

/** 直连时原样返回；镜像线路按「前缀 + 原始地址」拼接。 */
fun wrapWithMirror(url: String, mirror: AppUpdateMirror): String =
    if (url.isBlank() || mirror.prefix.isBlank()) url else mirror.prefix + url

/**
 * 下载候选地址：所选中线路优先，其余镜像按顺序作为备用，最后回退直连。
 *
 * 选中直连时只走直连，不擅自改走镜像。
 */
fun appUpdateUrlCandidates(url: String, selected: AppUpdateMirror): List<String> {
    if (url.isBlank()) return emptyList()
    if (selected.prefix.isBlank()) return listOf(url)
    val mirrors = listOf(selected) +
        APP_UPDATE_MIRRORS.filter { it.id != selected.id && it.prefix.isNotBlank() }
    return mirrors.map { wrapWithMirror(url, it) }.distinct() + url
}

/**
 * 检查更新（GitHub API）的候选地址。
 *
 * 部分镜像只代理 releases 下载、不代理 API（例如 wget.la 返回 403），
 * 这些线路直接跳过，避免每次检查都先吃一次必然的失败。
 */
fun appUpdateCheckCandidates(url: String, selected: AppUpdateMirror): List<String> {
    if (url.isBlank()) return emptyList()
    if (selected.prefix.isBlank()) return listOf(url)
    val mirrors = buildList {
        if (selected.supportsApi) add(selected)
        APP_UPDATE_MIRRORS
            .filter { it.id != selected.id && it.prefix.isNotBlank() && it.supportsApi }
            .forEach { add(it) }
    }
    return mirrors.map { wrapWithMirror(url, it) }.distinct() + url
}
/** Release 里的一个下载资源。 */
data class ReleaseApkAsset(val name: String, val downloadUrl: String)

/** `v1.2.6`、`1.2.6-beta1`、`1.2.6 更新` 统一归一成 `1.2.6`。 */
fun normalizeVersion(value: String): String = value.trim()
    .removePrefix("v")
    .removePrefix("V")
    .substringBefore(' ')
    .substringBefore('-')

/** 逐段比较语义化版本：left 比 right 新时返回正数，相同时返回 0。 */
fun compareVersion(left: String, right: String): Int {
    val leftParts = normalizeVersion(left).split('.').map { it.toIntOrNull() ?: 0 }
    val rightParts = normalizeVersion(right).split('.').map { it.toIntOrNull() ?: 0 }
    for (index in 0 until maxOf(leftParts.size, rightParts.size)) {
        val leftPart = leftParts.getOrElse(index) { 0 }
        val rightPart = rightParts.getOrElse(index) { 0 }
        if (leftPart != rightPart) return leftPart.compareTo(rightPart)
    }
    return 0
}

/** 系统读不到版本号时的占位值。 */
const val UNKNOWN_APP_VERSION = "unknown"

/** Release 版本是否比当前安装的版本更新。 */
fun isUpdateAvailable(remoteVersion: String, installedVersion: String): Boolean {
    val installed = normalizeVersion(installedVersion)
    // 读不到已安装版本时宁可不提示，也别每次启动都弹一次更新框。
    if (installed.isBlank() || installed == UNKNOWN_APP_VERSION) return false
    return compareVersion(remoteVersion, installed) > 0
}

/**
 * 从 Release 资源中挑出可下载的 APK。
 *
 * 优先匹配文件名里带版本号的那个（`jm-mobile_v{version}_{hash}.apk`），
 * 否则退回第一个 APK，避免发布时改了命名规则就完全下载不了。
 */
fun selectApkAsset(assets: List<ReleaseApkAsset>, version: String): ReleaseApkAsset? {
    val apkAssets = assets.filter {
        it.name.endsWith(".apk", ignoreCase = true) && it.downloadUrl.isNotBlank()
    }
    val expected = "jm-mobile_v${normalizeVersion(version)}"
    return apkAssets.firstOrNull { it.name.contains(expected, ignoreCase = true) }
        ?: apkAssets.firstOrNull()
}
