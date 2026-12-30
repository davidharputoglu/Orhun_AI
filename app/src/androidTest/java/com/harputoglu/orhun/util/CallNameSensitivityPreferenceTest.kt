package com.harputoglu.orhun.util

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Vérifie que le retrait du nom d'appel en écrit et en dictée lit la sensibilité
 * du mot d'activation réglée par l'utilisateur, pas la valeur par défaut.
 */
@RunWith(AndroidJUnit4::class)
class CallNameSensitivityPreferenceTest {

    private lateinit var context: Context
    private lateinit var prefs: UserPreferences
    private var savedAiName = ""
    private var savedWakeWord = ""
    private var savedAppellations = ""
    private var savedSensitivity = 0.5f
    private var savedIncognito = false
    private var savedUiLanguage = "fr"

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        prefs = UserPreferences(context)
        savedAiName = prefs.aiName
        savedWakeWord = prefs.wakeWord
        savedAppellations = prefs.aiAppellations
        savedSensitivity = prefs.wakeSensitivity
        savedIncognito = prefs.incognito
        savedUiLanguage = prefs.uiLanguage
        prefs.incognito = false
        prefs.uiLanguage = "fr"
        prefs.aiName = "Orhun"
        prefs.wakeWord = "Orhun"
        prefs.aiAppellations = ""
    }

    @After
    fun tearDown() {
        prefs.aiName = savedAiName
        prefs.wakeWord = savedWakeWord
        prefs.aiAppellations = savedAppellations
        prefs.wakeSensitivity = savedSensitivity
        prefs.incognito = savedIncognito
        prefs.uiLanguage = savedUiLanguage
    }

    @Test
    fun writtenAndDictatedCommandsUseTheWakeSensitivitySetting() {
        // Sensibilité basse : la faute de dictée « orun » n'est pas retirée, donc pas de calcul.
        prefs.wakeSensitivity = 0.1f
        assertNull(runBlocking { CommandRouter.handle(context, prefs, "orun, calcule 2+2") })

        // Sensibilité par défaut : « orun » est retiré et la commande est comprise.
        prefs.wakeSensitivity = 0.5f
        assertEquals("4", runBlocking { CommandRouter.handle(context, prefs, "orun, calcule 2+2") })

        // Nom long : deux fautes ne passent qu'à sensibilité haute (0.9), comme à l'oral.
        prefs.aiName = "orhunlar"
        prefs.wakeWord = "orhunlar"
        prefs.wakeSensitivity = 0.5f
        assertNull(runBlocking { CommandRouter.handle(context, prefs, "orhmlar, calcule 2+2") })
        prefs.wakeSensitivity = 0.9f
        assertEquals("4", runBlocking { CommandRouter.handle(context, prefs, "orhmlar, calcule 2+2") })
    }
}
