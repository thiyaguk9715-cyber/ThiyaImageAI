package com.thiya.imageai

import java.net.URI

/**
 * Single source of truth for launch target and performance tuning constants.
 * Always points exclusively to Arena AI's image generation & editing endpoint.
 */
object AppConfig {
    const val ARENA_IMAGE_URL: String = BuildConfig.ARENA_IMAGE_URL
    const val ARENA_HOST: String = "arena.ai"
    const val ARENA_IMAGE_PATH: String = "/image"

    /** Fast non-blocking warmup ceiling so app launch remains instant. */
    const val CUSTOM_TAB_WARMUP_TIMEOUT_MS: Long = 350L

    /** Brief minimum splash interval for a crisp 120Hz reveal without slowing launch. */
    const val MIN_SPLASH_DISPLAY_MS: Long = 180L

    /** Preferred browsers supporting Custom Tabs when the default browser does not. */
    val PREFERRED_CUSTOM_TAB_PACKAGES: List<String> = listOf(
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary",
        "com.brave.browser",
        "com.microsoft.emmx",
        "com.sec.android.app.sbrowser",
        "org.mozilla.firefox",
        "com.vivaldi.browser",
        "com.opera.browser",
    )

    /** Ensures the launch URL strictly targets https://arena.ai/image. */
    fun isAllowedLaunchUrl(url: String): Boolean {
        val parsed = runCatching { URI(url) }.getOrNull() ?: return false
        return parsed.scheme.equals("https", ignoreCase = true) &&
            parsed.host.equals(ARENA_HOST, ignoreCase = true) &&
            parsed.path == ARENA_IMAGE_PATH
    }
}
