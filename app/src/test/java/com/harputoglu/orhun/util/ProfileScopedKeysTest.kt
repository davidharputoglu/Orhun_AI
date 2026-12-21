package com.harputoglu.orhun.util

import com.harputoglu.orhun.data.local.prefs.StyleStoreNames
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ProfileScopedKeysTest {

    @Test
    fun mainProfileKeepsGlobalKeys() {
        assertEquals("preferred_message_app", UserPreferences.scopedKeyFor("preferred_message_app", 1L))
        assertEquals("preferred_message_app", UserPreferences.scopedKeyFor("preferred_message_app", 0L))
    }

    @Test
    fun otherProfilesUseSuffix() {
        assertEquals("preferred_message_app_p7", UserPreferences.scopedKeyFor("preferred_message_app", 7L))
        assertEquals("internet_mode_p3", UserPreferences.scopedKeyFor("internet_mode", 3L))
        assertEquals("ai_temperature_p2", UserPreferences.scopedKeyFor("ai_temperature", 2L))
    }

    @Test
    fun nonScopedKeysStayGlobal() {
        assertEquals("ui_language", UserPreferences.scopedKeyFor("ui_language", 7L))
        assertEquals("ai_name", UserPreferences.scopedKeyFor("ai_name", 9L))
    }

    @Test
    fun styleProfileNamesAreSanitized() {
        assertEquals("pro", StyleStoreNames.sanitize("  Pro  "))
        assertEquals("famille_2", StyleStoreNames.sanitize("Famille 2"))
        assertEquals("default", StyleStoreNames.sanitize("   "))
        assertEquals("default", StyleStoreNames.sanitize("!!!"))
        assertEquals(20, StyleStoreNames.sanitize("abcdefghijklmnopqrstuvwxyz").length)
        assertNotEquals("pro", StyleStoreNames.sanitize("perso"))
    }
}
