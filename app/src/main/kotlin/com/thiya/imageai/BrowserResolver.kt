package com.thiya.imageai

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.browser.customtabs.CustomTabsService

/**
 * Resolves the best installed Custom Tabs provider while respecting the user's
 * default browser so existing Google Sign-In sessions remain persistent.
 */
object BrowserResolver {

    /**
     * Pure selection function kept free of Android dependencies for unit testing.
     */
    fun selectBestCustomTabsPackage(
        defaultBrowserPackage: String?,
        customTabsProviders: List<String>,
    ): String? {
        if (customTabsProviders.isEmpty()) return null

        val uniqueProviders = customTabsProviders.distinct()
        if (!defaultBrowserPackage.isNullOrBlank() && defaultBrowserPackage in uniqueProviders) {
            return defaultBrowserPackage
        }

        for (preferred in AppConfig.PREFERRED_CUSTOM_TAB_PACKAGES) {
            if (preferred in uniqueProviders) {
                return preferred
            }
        }

        return uniqueProviders.firstOrNull()
    }

    fun findCustomTabsPackage(context: Context, uri: Uri): String? {
        val pm = context.packageManager
        val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }

        val defaultResolved = resolveActivityPackage(pm, viewIntent)
        val candidateActivities = queryActivityPackages(pm, viewIntent)

        val providers = candidateActivities.filter { pkg ->
            val serviceIntent = Intent(CustomTabsService.ACTION_CUSTOM_TABS_CONNECTION).apply {
                setPackage(pkg)
            }
            resolveServiceExists(pm, serviceIntent)
        }

        return selectBestCustomTabsPackage(
            defaultBrowserPackage = defaultResolved,
            customTabsProviders = providers,
        )
    }

    fun buildExternalBrowserFallbackIntent(uri: Uri): Intent {
        return Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun resolveActivityPackage(pm: PackageManager, intent: Intent): String? {
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveActivity(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        val pkg = resolved?.activityInfo?.packageName ?: return null
        // Ignore the Android chooser resolver pseudo-package
        return if (pkg == "android" || pkg.contains("resolver", ignoreCase = true)) null else pkg
    }

    private fun queryActivityPackages(pm: PackageManager, intent: Intent): List<String> {
        val infos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        }
        return infos.mapNotNull { it.activityInfo?.packageName }.distinct()
    }

    private fun resolveServiceExists(pm: PackageManager, intent: Intent): Boolean {
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.resolveService(
                intent,
                PackageManager.ResolveInfoFlags.of(0L),
            )
        } else {
            @Suppress("DEPRECATION")
            pm.resolveService(intent, 0)
        }
        return resolved != null
    }
}
