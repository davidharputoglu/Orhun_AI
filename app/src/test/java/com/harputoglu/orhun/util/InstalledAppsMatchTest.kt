package com.harputoglu.orhun.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InstalledAppsMatchTest {

    private val apps = listOf(
        InstalledApps.App("WhatsApp", "com.whatsapp"),
        InstalledApps.App("WhatsApp Business", "com.whatsapp.w4b"),
        InstalledApps.App("Paramètres", "com.android.settings"),
        InstalledApps.App("Leboncoin", "fr.leboncoin"),
        InstalledApps.App("Google Maps", "com.google.android.apps.maps"),
        InstalledApps.App("Photos", "com.google.android.apps.photos"),
        InstalledApps.App("YouTube Music", "com.google.android.apps.youtube.music")
    )

    @Test
    fun anyInstalledAppIsFoundByName() {
        assertEquals("com.whatsapp", InstalledApps.match("whatsapp", apps)?.packageName)
        assertEquals("com.android.settings", InstalledApps.match("parametres", apps)?.packageName)
        assertEquals("fr.leboncoin", InstalledApps.match("LeBonCoin", apps)?.packageName)
        assertEquals("com.google.android.apps.maps", InstalledApps.match("Google Maps", apps)?.packageName)
        assertEquals("com.google.android.apps.youtube.music", InstalledApps.match("youtube music", apps)?.packageName)
    }

    @Test
    fun partialAndReorderedNamesAreAccepted() {
        assertEquals("com.google.android.apps.maps", InstalledApps.match("maps", apps)?.packageName)
        assertEquals("com.google.android.apps.photos", InstalledApps.match("photo", apps)?.packageName)
        assertEquals("com.whatsapp.w4b", InstalledApps.match("business whatsapp", apps)?.packageName)
    }

    @Test
    fun spellingMistakesStillFindTheApp() {
        assertEquals("com.whatsapp", InstalledApps.match("watsap", apps)?.packageName)
        assertEquals("com.android.settings", InstalledApps.match("parametre", apps)?.packageName)
    }

    @Test
    fun unknownOrTooShortQueriesDoNotOpenAnApp() {
        assertNull(InstalledApps.match("zzzz", apps))
        assertNull(InstalledApps.match("a", apps))
        assertNull(InstalledApps.match("", apps))
    }
}
