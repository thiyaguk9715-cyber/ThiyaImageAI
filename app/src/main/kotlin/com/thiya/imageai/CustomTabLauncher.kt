package com.thiya.imageai

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.DrawableRes
import androidx.appcompat.content.res.AppCompatResources
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsCallback
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import androidx.browser.customtabs.CustomTabsServiceConnection
import androidx.browser.customtabs.CustomTabsSession
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri

/**
 * Manages Custom Tabs pre-warming and launches https://arena.ai/image with a minimal,
 * AMOLED pure black Nothing OS styled toolbar, URL bar hiding on scroll, persistent
 * browser session (for Google Login), and clean external browser fallback.
 */
class CustomTabLauncher(
    private val context: Context,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var serviceConnection: CustomTabsServiceConnection? = null
    private var customTabsClient: CustomTabsClient? = null
    private var customTabsSession: CustomTabsSession? = null
    private var boundPackage: String? = null
    private var warmupTimeoutRunnable: Runnable? = null

    sealed interface LaunchResult {
        data object LaunchedInCustomTab : LaunchResult
        data object LaunchedInExternalBrowser : LaunchResult
        data object NoBrowserAvailable : LaunchResult
    }

    /**
     * Binds and warms up the Custom Tabs provider when available, calling [onReady]
     * at most once when connected or when [AppConfig.CUSTOM_TAB_WARMUP_TIMEOUT_MS] elapses.
     */
    fun warmUpAndLaunch(onReady: (resolvedPackage: String?) -> Unit) {
        val targetUri = AppConfig.ARENA_IMAGE_URL.toUri()
        require(AppConfig.isAllowedLaunchUrl(AppConfig.ARENA_IMAGE_URL)) {
            "Launch URL must strictly target https://arena.ai/image"
        }

        val resolvedPackage = BrowserResolver.findCustomTabsPackage(context, targetUri)
        if (resolvedPackage == null) {
            onReady(null)
            return
        }

        if (customTabsClient != null && boundPackage == resolvedPackage) {
            customTabsSession?.mayLaunchUrl(targetUri, null, null)
            onReady(resolvedPackage)
            return
        }

        cancelPendingWarmup()
        releaseServiceConnectionOnly()
        var completed = false
        val finishOnce = {
            if (!completed) {
                completed = true
                cancelPendingWarmup()
                onReady(resolvedPackage)
            }
        }

        val timeout = Runnable { finishOnce() }
        warmupTimeoutRunnable = timeout
        mainHandler.postDelayed(timeout, AppConfig.CUSTOM_TAB_WARMUP_TIMEOUT_MS)

        val connection = object : CustomTabsServiceConnection() {
            override fun onCustomTabsServiceConnected(name: ComponentName, client: CustomTabsClient) {
                customTabsClient = client
                boundPackage = resolvedPackage
                client.warmup(0L)
                customTabsSession = client.newSession(CustomTabsCallback())?.also { session ->
                    session.mayLaunchUrl(targetUri, null, null)
                }
                finishOnce()
            }

            override fun onServiceDisconnected(name: ComponentName) {
                customTabsClient = null
                customTabsSession = null
                boundPackage = null
            }
        }

        serviceConnection = connection
        val bound = runCatching {
            CustomTabsClient.bindCustomTabsService(context, resolvedPackage, connection)
        }.getOrDefault(false)

        if (!bound) {
            serviceConnection = null
            finishOnce()
        }
    }

    /**
     * Opens https://arena.ai/image in a full-screen AMOLED Custom Tab if available,
     * otherwise falls back cleanly to the default external browser.
     */
    fun launch(activityContext: Context, resolvedPackage: String?): LaunchResult {
        val targetUri = AppConfig.ARENA_IMAGE_URL.toUri()
        require(AppConfig.isAllowedLaunchUrl(AppConfig.ARENA_IMAGE_URL)) {
            "Launch URL must strictly target https://arena.ai/image"
        }

        if (resolvedPackage != null) {
            val customTabsIntent = buildCustomTabsIntent(resolvedPackage)
            val launched = tryLaunchCustomTab(activityContext, customTabsIntent, targetUri)
            if (launched) return LaunchResult.LaunchedInCustomTab
        }

        return if (tryLaunchExternalBrowser(activityContext, targetUri)) {
            LaunchResult.LaunchedInExternalBrowser
        } else {
            LaunchResult.NoBrowserAvailable
        }
    }

    fun cancelPendingWarmup() {
        warmupTimeoutRunnable?.let(mainHandler::removeCallbacks)
        warmupTimeoutRunnable = null
    }

    fun release() {
        cancelPendingWarmup()
        releaseServiceConnectionOnly()
    }

    private fun releaseServiceConnectionOnly() {
        val conn = serviceConnection
        serviceConnection = null
        customTabsClient = null
        customTabsSession = null
        boundPackage = null
        if (conn != null) {
            runCatching { context.unbindService(conn) }
        }
    }

    private fun buildCustomTabsIntent(targetPackage: String): CustomTabsIntent {
        val amoledBlack = ContextCompat.getColor(context, R.color.amoled_black)
        val dividerColor = ContextCompat.getColor(context, R.color.hairline_subtle)

        val amoledScheme = CustomTabColorSchemeParams.Builder()
            .setToolbarColor(amoledBlack)
            .setSecondaryToolbarColor(amoledBlack)
            .setNavigationBarColor(amoledBlack)
            .setNavigationBarDividerColor(dividerColor)
            .build()

        val builder = CustomTabsIntent.Builder(customTabsSession)
            .setColorScheme(CustomTabsIntent.COLOR_SCHEME_DARK)
            .setDefaultColorSchemeParams(amoledScheme)
            .setColorSchemeParams(CustomTabsIntent.COLOR_SCHEME_DARK, amoledScheme)
            .setColorSchemeParams(CustomTabsIntent.COLOR_SCHEME_LIGHT, amoledScheme)
            .setShowTitle(true)
            .setUrlBarHidingEnabled(true)
            .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
            .setBookmarksButtonEnabled(false)
            .setDownloadButtonEnabled(true)
            .setSendToExternalDefaultHandlerEnabled(false)
            .setInstantAppsEnabled(false)
            .setCloseButtonPosition(CustomTabsIntent.CLOSE_BUTTON_POSITION_START)
            .setStartAnimations(
                context,
                R.anim.tab_enter_fade_slide,
                R.anim.app_exit_fade,
            )
            .setExitAnimations(
                context,
                R.anim.app_enter_fade,
                R.anim.tab_exit_fade_slide,
            )

        vectorToBitmap(R.drawable.ic_close_minimal)?.let { closeBitmap ->
            builder.setCloseButtonIcon(closeBitmap)
        }

        val customTabsIntent = builder.build()
        customTabsIntent.intent.setPackage(targetPackage)
        customTabsIntent.intent.putExtra(
            Intent.EXTRA_REFERRER,
            "android-app://${context.packageName}".toUri(),
        )
        return customTabsIntent
    }

    private fun tryLaunchCustomTab(
        activityContext: Context,
        customTabsIntent: CustomTabsIntent,
        uri: Uri,
    ): Boolean {
        return try {
            customTabsIntent.launchUrl(activityContext, uri)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalStateException) {
            false
        }
    }

    private fun tryLaunchExternalBrowser(activityContext: Context, uri: Uri): Boolean {
        val fallback = BrowserResolver.buildExternalBrowserFallbackIntent(uri)
        return try {
            activityContext.startActivity(fallback)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun vectorToBitmap(@DrawableRes drawableResId: Int): Bitmap? {
        val drawable = AppCompatResources.getDrawable(context, drawableResId)?.mutate()
            ?: return null
        val sizePx = context.resources.getDimensionPixelSize(R.dimen.custom_tab_icon_size)
        val bitmap = createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }
}
