package com.thiya.imageai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppConfigTest {

    @Test
    fun defaultUrl_pointsExclusivelyToArenaImage() {
        assertEquals("https://arena.ai/image", AppConfig.ARENA_IMAGE_URL)
        assertTrue(AppConfig.isAllowedLaunchUrl(AppConfig.ARENA_IMAGE_URL))
    }

    @Test
    fun allowedUrlValidator_rejectsGeneralHomepageAndOtherPaths() {
        assertFalse(AppConfig.isAllowedLaunchUrl("https://arena.ai/"))
        assertFalse(AppConfig.isAllowedLaunchUrl("https://arena.ai"))
        assertFalse(AppConfig.isAllowedLaunchUrl("https://arena.ai/chat"))
        assertFalse(AppConfig.isAllowedLaunchUrl("https://arena.ai/video"))
        assertFalse(AppConfig.isAllowedLaunchUrl("http://arena.ai/image"))
        assertFalse(AppConfig.isAllowedLaunchUrl("https://example.com/image"))
    }
}
