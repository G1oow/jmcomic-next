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
 * 线路测速探针：raw.githubusercontent.com 的 Range 请求不消耗 GitHub API 匿名限额
 * （直连 api.github.com 的探测会消耗 60 次/小时/IP 的额度）。
 */
const val APP_UPDATE_PROBE_URL =
    "https://raw.githubusercontent.com/$APP_UPDATE_REPO_OWNER/$APP_UPDATE_REPO_NAME/main/README.md"

/**
 * 更新检查与下载的镜像线路。
 *
 * 前缀为空表示直连 GitHub；其余按「镜像前缀 + 原始 URL」拼接，
 * 例如 `https://wget.la/https://github.com/.../x.apk`。
 *
 * 各线路能代理的域名并不相同：部分镜像只代理下载资产、不代理 api.github.com
 * （monlor / ddayh 返回 404、053000 返回 403），这类线路只参与下载，不参与检查更新。
 * 默认偏好是 [APP_UPDATE_MIRROR_AUTO]：先测速再排序（见 AppUpdateSpeedTester）。
 */
data class AppUpdateMirror(
    val id: String,
    val label: String,
    val prefix: String,
    /** 是否支持代理 `api.github.com`；只代理下载的镜像设为 false。 */
    val supportsApi: Boolean = true,
)

/** 偏好里的「自动」哨兵值：不对应具体线路，按测速结果选优。 */
const val APP_UPDATE_MIRROR_AUTO = "auto"
const val APP_UPDATE_MIRROR_GH_PROXY = "gh-proxy"
const val APP_UPDATE_MIRROR_EDGEONE = "edgeone"
const val APP_UPDATE_MIRROR_WGET = "wget"
const val APP_UPDATE_MIRROR_MONLOR = "monlor"
const val APP_UPDATE_MIRROR_DDAYH = "ddayh"
const val APP_UPDATE_MIRROR_GH_053000 = "ghproxy_053000"
const val APP_UPDATE_MIRROR_GH_PROXY_COM = "gh-proxy-com"
const val APP_UPDATE_MIRROR_DIRECT = "direct"

/** 线路声明顺序：测速无结果时的兜底顺序，直连固定排最后。 */
val APP_UPDATE_MIRRORS: List<AppUpdateMirror> = listOf(
    AppUpdateMirror(APP_UPDATE_MIRROR_EDGEONE, "edgeone.gh-proxy.org", "https://edgeone.gh-proxy.org/"),
    AppUpdateMirror(APP_UPDATE_MIRROR_GH_PROXY, "hk.gh-proxy.org", "https://hk.gh-proxy.org/"),
    AppUpdateMirror(APP_UPDATE_MIRROR_WGET, "wget.la", "https://wget.la/"),
    AppUpdateMirror(APP_UPDATE_MIRROR_MONLOR, "gh.monlor.com", "https://gh.monlor.com/", supportsApi = false),
    AppUpdateMirror(APP_UPDATE_MIRROR_DDAYH, "hub.ddayh.com", "https://hub.ddayh.com/", supportsApi = false),
    AppUpdateMirror(APP_UPDATE_MIRROR_GH_053000, "ghproxy.053000.xyz", "https://ghproxy.053000.xyz/", supportsApi = false),
    AppUpdateMirror(APP_UPDATE_MIRROR_GH_PROXY_COM, "gh-proxy.com", "https://gh-proxy.com/"),
    AppUpdateMirror(APP_UPDATE_MIRROR_DIRECT, "直连 GitHub", ""),
)

/** 默认偏好：自动（测速选优）。 */
const val DEFAULT_APP_UPDATE_MIRROR_ID = APP_UPDATE_MIRROR_AUTO

/** 能够代理 `api.github.com` 的线路（用于检查更新）。 */
val APP_UPDATE_API_MIRRORS: List<AppUpdateMirror> = APP_UPDATE_MIRRORS.filter { it.supportsApi }

/**
 * 把偏好值解析成「手动选中的线路」；null 表示自动（含 [APP_UPDATE_MIRROR_AUTO]、
 * 缺失值与未知值）。
 */
fun parseAppUpdateMirrorPreference(id: String?): AppUpdateMirror? =
    APP_UPDATE_MIRRORS.firstOrNull { it.id == id }

/** 必须拿到具体线路时的兜底：空值、auto 与未知 id 都回落到第一条镜像。 */
fun findAppUpdateMirror(id: String): AppUpdateMirror =
    parseAppUpdateMirrorPreference(id) ?: APP_UPDATE_MIRRORS.first()

/** 直连时原样返回；镜像线路按「前缀 + 原始地址」拼接。 */
fun wrapWithMirror(url: String, mirror: AppUpdateMirror): String =
    if (url.isBlank() || mirror.prefix.isBlank()) url else mirror.prefix + url

/**
 * 线路尝试顺序（纯函数，可 JVM 单测）：
 * 1. 选中直连：只返回直连，不擅自改走镜像；
 * 2. 选中具体线路：以它为首选，其余候选按声明顺序兜底（选中线路不在候选集里时自动过滤）；
 * 3. 自动（selected 为空）：按 [ranked] 测速排名排序，未进排名的候选接在后面；
 * 4. 候选先按能力过滤（needApi = true 时剔除不能代理 API 的镜像），直连固定垫底。
 */
fun appUpdateMirrorChain(
    selected: AppUpdateMirror?,
    needApi: Boolean = false,
    ranked: List<AppUpdateMirror> = emptyList(),
): List<AppUpdateMirror> {
    if (selected?.id == APP_UPDATE_MIRROR_DIRECT) {
        return listOf(APP_UPDATE_MIRRORS.first { it.id == APP_UPDATE_MIRROR_DIRECT })
    }
    val candidates = if (needApi) APP_UPDATE_API_MIRRORS else APP_UPDATE_MIRRORS
    val mirrors = candidates.filter { it.prefix.isNotBlank() }
    val preferred = selected?.let { listOf(it) } ?: ranked
    val ordered = preferred
        .filter { candidate -> mirrors.any { it.id == candidate.id } }
        .distinctBy { it.id } +
        mirrors.filter { mirror -> preferred.none { it.id == mirror.id } }
    val direct = candidates.firstOrNull { it.id == APP_UPDATE_MIRROR_DIRECT }
    return if (direct == null) ordered else ordered + direct
}

/**
 * 下载候选地址：所选中线路优先，其余镜像按顺序作为备用，最后回退直连。
 *
 * 选中直连时只走直连，不擅自改走镜像。
 */
fun appUpdateUrlCandidates(
    url: String,
    selected: AppUpdateMirror?,
    ranked: List<AppUpdateMirror> = emptyList(),
): List<String> {
    if (url.isBlank()) return emptyList()
    return appUpdateMirrorChain(selected, needApi = false, ranked = ranked)
        .map { wrapWithMirror(url, it) }
        .distinct()
}

/**
 * 检查更新（GitHub API）的候选地址。
 *
 * 部分镜像只代理 releases 下载、不代理 API（例如 monlor 返回 404、053000 返回 403），
 * 这些线路直接跳过，避免每次检查都先吃一次必然的失败。
 */
fun appUpdateCheckCandidates(
    url: String,
    selected: AppUpdateMirror?,
    ranked: List<AppUpdateMirror> = emptyList(),
): List<String> {
    if (url.isBlank()) return emptyList()
    return appUpdateMirrorChain(selected, needApi = true, ranked = ranked)
        .map { wrapWithMirror(url, it) }
        .distinct()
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
