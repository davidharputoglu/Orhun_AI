package com.harputoglu.orhun.ui.tv

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Lance le vrai TvHomeActivity avec un micro physique absent simulé et vérifie
 * que le câblage de l'écran TV masque le bouton « Parler » et la carte vocale.
 */
@RunWith(AndroidJUnit4::class)
class TvVoiceRealScreenUiTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefs = UserPreferences(context)
    private var oldOnboarding = false
    private var oldLanguage = "fr"
    private var oldTheme = UserPreferences.THEME_SYSTEM
    private var oldSync = false
    private var oldWake = false
    private var oldIncognito = false

    private val prepare = object : ExternalResource() {
        override fun before() {
            oldOnboarding = prefs.onboardingDone
            oldLanguage = prefs.uiLanguage
            oldTheme = prefs.appTheme
            oldSync = prefs.syncEnabled
            oldWake = prefs.wakeWordEnabled
            oldIncognito = prefs.incognito
            prefs.incognito = false
            prefs.uiLanguage = "fr"
            prefs.appTheme = UserPreferences.THEME_DARK
            prefs.syncEnabled = false
            prefs.wakeWordEnabled = false
            prefs.onboardingDone = true
            TvVoiceRemote.physicalMicrophoneOverrideForTest = false
        }

        override fun after() {
            TvVoiceRemote.physicalMicrophoneOverrideForTest = null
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
    fun missingMicrophoneHidesTalkButtonAndVoiceCardOnRealTvScreen() {
        // Textes dans la langue réellement affichée par l'activité (fr).
        val talkLabel = composeRule.activity.getString(R.string.tvx_voice)
        val voiceCardTitle = composeRule.activity.getString(R.string.tvx_action_voice)
        val assistantTitle = composeRule.activity.getString(R.string.tvx_assistant_title)
        // L'écran TV réel est bien composé (le clavier peut masquer le haut).
        composeRule.onNodeWithText(assistantTitle).assertExists()
        // Le câblage transmet l'absence de micro : les deux contrôles vocaux sont masqués.
        composeRule.onNodeWithText(talkLabel).assertDoesNotExist()
        composeRule.onNodeWithText(voiceCardTitle).assertDoesNotExist()
    }
}
