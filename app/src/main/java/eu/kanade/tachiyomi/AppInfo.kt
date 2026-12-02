package eu.kanade.tachiyomi

import com.pylypchuk.simba.BuildConfig

/**
 * Used by extensions (API from Mihon, Apache-2.0).
 */
@Suppress("UNUSED")
object AppInfo {
    /** @since extension-lib 1.3 */
    fun getVersionCode(): Int = BuildConfig.VERSION_CODE

    /** @since extension-lib 1.3 */
    fun getVersionName(): String = BuildConfig.VERSION_NAME

    /** @since extension-lib 1.5 */
    fun getSupportedImageMimeTypes(): List<String> =
        listOf("image/jpeg", "image/png", "image/gif", "image/webp", "image/avif", "image/heif", "image/jxl")
}
