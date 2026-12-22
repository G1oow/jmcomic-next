package com.par9uet.jm.storage

import com.par9uet.jm.utils.APP_UPDATE_MIRROR_AUTO
import com.par9uet.jm.utils.parseAppUpdateMirrorPreference

/**
 * 自动检查更新的轻量状态：用户选择跳过的版本。
 *
 * 只影响提示节奏，丢了最多多提示一次，所以跟其他小体量配置一样走 [SecureStorage]。
 */
class AppUpdateStorage(
    private val secureStorage: SecureStorage,
) {
    fun getSkippedVersion(): String =
        secureStorage.get<String>(KEY_SKIPPED_VERSION, String::class.java).orEmpty()

    /** 传空字符串表示清除跳过记录。 */
    fun setSkippedVersion(version: String) {
        if (version.isBlank()) {
            secureStorage.remove(KEY_SKIPPED_VERSION)
        } else {
            secureStorage.set(KEY_SKIPPED_VERSION, version)
        }
    }

    /** 更新线路 id；未设置、auto 或已失效时返回自动（测速选优）。 */
    fun getMirrorId(): String {
        val saved = secureStorage.get<String>(KEY_MIRROR_ID, String::class.java).orEmpty()
        if (saved == APP_UPDATE_MIRROR_AUTO) return APP_UPDATE_MIRROR_AUTO
        return parseAppUpdateMirrorPreference(saved)?.id ?: APP_UPDATE_MIRROR_AUTO
    }

    fun setMirrorId(id: String) {
        val normalized = parseAppUpdateMirrorPreference(id)?.id ?: APP_UPDATE_MIRROR_AUTO
        secureStorage.set(KEY_MIRROR_ID, normalized)
    }

    private companion object {
        const val KEY_MIRROR_ID = "app_update_mirror_id"
        const val KEY_SKIPPED_VERSION = "app_update_skipped_version"
    }
}
