package com.harputoglu.orhun.ui.tv

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.LanguagePacks
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Lance le vrai TvHomeActivity en russe avec un ancien pack russe v2 déjà
 * téléchargé dans files/language-packs et vérifie que les textes plus récents
 * livrés dans l'APK (pack russe v3) remplacent les anciens textes.
 */
@RunWith(AndroidJUnit4::class)
class TvRussianPackUpdateRealScreenUiTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefs = UserPreferences(context)

    private val oldNotesDesc = "Читайте, создавайте и ищите свои заметки"
    private val oldAiDesc = "Ведите диалог и управляйте локальными моделями"
    private val newNotesDesc = "Читайте, создавайте и ищите заметки"
    private val newAiDesc = "Общайтесь с локальными моделями"

    private var oldOnboarding = false
    private var oldLanguage = "fr"
    private var oldTheme = UserPreferences.THEME_SYSTEM
    private var oldSync = false
    private var oldWake = false
    private var oldIncognito = false
    private var oldPackBytes: ByteArray? = null

    private fun oldDownloadedRussianJson(): String = JSONObject()
        .put("code", "ru")
        .put("name", "Русский")
        .put("version", 2)
        .put(
            "strings",
            JSONObject()
                .put("tvx_card_notes_desc", oldNotesDesc)
                .put("tvx_card_ai_desc", oldAiDesc)
        )
        .toString()

    /** Efface seulement le cache mémoire, pour relire le pack présent sur disque. */
    private fun clearCache() {
        val cacheField = LanguagePacks::class.java.getDeclaredField("cache").apply {
            isAccessible = true
        }
        (cacheField.get(LanguagePacks) as MutableMap<*, *>).clear()
    }

    private val prepare = object : ExternalResource() {
        override fun before() {
            oldOnboarding = prefs.onboardingDone
            oldLanguage = prefs.uiLanguage
            oldTheme = prefs.appTheme
            oldSync = prefs.syncEnabled
            oldWake = prefs.wakeWordEnabled
            oldIncognito = prefs.incognito
            val file = LanguagePacks.file(context, "ru")
            oldPackBytes = if (file.isFile) file.readBytes() else null
            try {
                LanguagePacks.delete(context, "ru")
                file.parentFile?.mkdirs()
                file.writeText(oldDownloadedRussianJson(), Charsets.UTF_8)
                clearCache()
            } catch (_: Throwable) {
                // Le test échouera sur les textes si le pack n'a pas pu être posé.
            }
            prefs.incognito = false
            prefs.uiLanguage = "ru"
            prefs.appTheme = UserPreferences.THEME_DARK
            prefs.syncEnabled = false
            prefs.wakeWordEnabled = false
            prefs.onboardingDone = true
        }

        override fun after() {
            val file = LanguagePacks.file(context, "ru")
            runCatching {
                LanguagePacks.delete(context, "ru")
                val previous = oldPackBytes
                if (previous != null) {
                    file.parentFile?.mkdirs()
                    file.writeBytes(previous)
                }
                clearCache()
            }
            prefs.uiLanguage = oldLanguage
            prefs.appTheme = oldTheme
            prefs.syncEnabled = oldSync
            prefs.wakeWordEnabled = oldWake
            prefs.onboardingDone = oldOnboarding
            prefs.incognito = oldIncognito
        }
    }

    private val composeRule = createAndroidComposeRule<TvHomeActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(prepare).around(composeRule)

    @Test
    fun oldDownloadedRussianV2DoesNotHideBundledV3TextsOnRealTvScreen() {
        // Les anciens textes du pack téléchargé v2 ne sont plus affichés.
        composeRule.onNodeWithText(oldNotesDesc).assertDoesNotExist()
        composeRule.onNodeWithText(oldAiDesc).assertDoesNotExist()
        // Les textes v3 livrés dans l'APK sont affichés sur les cartes TV.
        composeRule.onNodeWithText(newNotesDesc).assertExists()
        composeRule.onNodeWithText(newAiDesc).assertExists()
    }
}
