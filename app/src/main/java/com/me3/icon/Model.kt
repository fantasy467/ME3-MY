package com.me3.icon

import androidx.compose.ui.graphics.ImageBitmap

data class AppItem(
    val label: String,
    val packageName: String,
    val components: List<String>,
    val versionName: String,
    val versionCode: Long,
    val isWebApk: Boolean,
    val firstInstallTime: Long,
    val icon: ImageBitmap?,
    /** 入口的原始组件名（alias 形式）；仅用于匹配，不导出。 */
    val aliases: List<String> = emptyList(),
) {
    fun isAdapted(adapted: Set<String>): Boolean =
        components.any { it in adapted } || aliases.any { it in adapted }
}

enum class AppFilter { ALL, UNADAPTED, ADAPTED }

enum class AppSort { NAME, STATUS, INSTALL_TIME }
