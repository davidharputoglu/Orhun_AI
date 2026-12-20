package com.harputoglu.orhun

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests instrumentés de base (appareil ou émulateur requis).
 * Non exécutés lors du développement : la compilation et les tests JVM sont vérifiés.
 */
@RunWith(AndroidJUnit4::class)
class AppSmokeTest {

    @Test
    fun packageNameIsCorrect() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.harputoglu.orhun", context.packageName)
    }

    @Test
    fun appResourcesLoad() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertTrue(context.getString(R.string.app_name).isNotBlank())
    }
}
