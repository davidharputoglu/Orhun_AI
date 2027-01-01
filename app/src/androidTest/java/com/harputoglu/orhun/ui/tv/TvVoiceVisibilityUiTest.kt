package com.harputoglu.orhun.ui.tv

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.harputoglu.orhun.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Vérifie que le bouton « Parler » et la carte vocale « Parler à Orhun » sont
 * masqués quand l'interface vocale TV n'est pas disponible, notamment sur un
 * appareil sans micro physique.
 */
@RunWith(AndroidJUnit4::class)
class TvVoiceVisibilityUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val talkLabel = context.getString(R.string.tvx_voice)
    private val voiceCardTitle = context.getString(R.string.tvx_action_voice)

    private fun setVoiceControls(voiceAvailable: Boolean) {
        composeRule.setContent {
            MaterialTheme {
                Column {
                    TvTalkButton(voiceAvailable = voiceAvailable, onClick = {})
                    TvVoiceCard(voiceAvailable = voiceAvailable, onClick = {})
                }
            }
        }
    }

    @Test
    fun noMicrophoneHidesTalkButtonAndVoiceCard() {
        // Sans micro physique, TvVoiceRemote.isSpeechRecognitionAvailable renvoie
        // faux, même si un service de reconnaissance vocale est présent.
        setVoiceControls(voiceAvailable = false)
        composeRule.onNodeWithText(talkLabel).assertDoesNotExist()
        composeRule.onNodeWithText(voiceCardTitle).assertDoesNotExist()
    }

    @Test
    fun microphoneAvailableShowsTalkButtonAndVoiceCard() {
        setVoiceControls(voiceAvailable = true)
        composeRule.onNodeWithText(talkLabel).assertIsDisplayed()
        composeRule.onNodeWithText(voiceCardTitle).assertIsDisplayed()
    }
}
