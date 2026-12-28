package com.thiya.imageai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BrowserResolverTest {

    @Test
    fun returnsNullWhenNoCustomTabsProvidersExist() {
        assertNull(
            BrowserResolver.selectBestCustomTabsPackage(
                defaultBrowserPackage = "com.android.chrome",
                customTabsProviders = emptyList(),
            ),
        )
    }

    @Test
    fun respectsDefaultBrowserWhenItSupportsCustomTabs() {
        val selected = BrowserResolver.selectBestCustomTabsPackage(
            defaultBrowserPackage = "com.brave.browser",
            customTabsProviders = listOf("com.android.chrome", "com.brave.browser"),
        )
        assertEquals("com.brave.browser", selected)
    }

    @Test
    fun fallsBackToPreferredOrderWhenDefaultBrowserLacksCustomTabs() {
        val selected = BrowserResolver.selectBestCustomTabsPackage(
            defaultBrowserPackage = "com.some.basic.browser",
            customTabsProviders = listOf("com.opera.browser", "com.android.chrome", "com.microsoft.emmx"),
        )
        assertEquals("com.android.chrome", selected)
    }

    @Test
    fun selectsFirstAvailableProviderWhenNoneAreInPreferredList() {
        val selected = BrowserResolver.selectBestCustomTabsPackage(
            defaultBrowserPackage = null,
            customTabsProviders = listOf("com.custom.tabs.browser"),
        )
        assertEquals("com.custom.tabs.browser", selected)
    }
}
