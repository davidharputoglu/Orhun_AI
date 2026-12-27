package com.harputoglu.orhun.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RobotSizeSettingsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val presets = listOf(
        Triple(UserPreferences.ROBOT_TINY, R.string.robot_size_tiny, 48),
        Triple(UserPreferences.ROBOT_SMALL, R.string.robot_size_small, 80),
        Triple(UserPreferences.ROBOT_MEDIUM, R.string.robot_size_medium, 120),
        Triple(UserPreferences.ROBOT_LARGE, R.string.robot_size_large, 160)
    )

    private fun text(id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun expectedPresetLabel(labelId: Int, dp: Int): String =
        "${text(labelId)} (${text(R.string.robot_size_dp_value, dp)})"

    private fun setRobotSizeHarness(
        initialSize: String = UserPreferences.ROBOT_MEDIUM,
        initialDp: Int = 0
    ) {
        composeRule.setContent {
            var size by remember { mutableStateOf(initialSize) }
            var sizeDp by remember { mutableIntStateOf(initialDp) }
            MaterialTheme {
                RobotSizeControls(
                    size = size,
                    sizeDp = sizeDp,
                    onPresetSelected = {
                        size = it
                        sizeDp = 0
                    },
                    onSizeDpChange = {
                        sizeDp = it.coerceIn(
                            UserPreferences.ROBOT_MIN_DP,
                            UserPreferences.ROBOT_MAX_DP
                        )
                    }
                )
            }
        }
    }

    private fun label(): SemanticsNodeInteraction =
        composeRule.onNodeWithTag(ROBOT_SIZE_LABEL_TAG)

    private fun assertOnlyPresetSelected(selectedPreset: String) {
        presets.forEach { (preset, _, _) ->
            val node = composeRule.onNodeWithTag(robotSizePresetTag(preset))
            if (preset == selectedPreset) node.assertIsSelected() else node.assertIsNotSelected()
        }
    }

    @Test
    fun defaultLabelShowsMediumPresetAndRangeHelp() {
        setRobotSizeHarness()
        label().assertTextEquals(expectedPresetLabel(R.string.robot_size_medium, 120))
        composeRule.onNodeWithText(text(R.string.settings_robot_size_range)).assertIsDisplayed()
        assertOnlyPresetSelected(UserPreferences.ROBOT_MEDIUM)
    }

    @Test
    fun presetChipsUpdateLabelAndSelection() {
        setRobotSizeHarness()
        presets.forEach { (preset, labelId, dp) ->
            composeRule.onNodeWithTag(robotSizePresetTag(preset)).performClick()
            label().assertTextEquals(expectedPresetLabel(labelId, dp))
            assertOnlyPresetSelected(preset)
        }
    }

    @Test
    fun sliderShowsCustomLabelThenPresetLabelAtBounds() {
        setRobotSizeHarness()
        val slider = composeRule.onNodeWithTag(ROBOT_SIZE_SLIDER_TAG)

        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(77f) }
        label().assertTextEquals(text(R.string.settings_robot_size_value, 77))
        presets.forEach { (preset, _, _) ->
            composeRule.onNodeWithTag(robotSizePresetTag(preset)).assertIsNotSelected()
        }

        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(36f) }
        label().assertTextEquals(text(R.string.settings_robot_size_value, 36))

        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(160f) }
        label().assertTextEquals(expectedPresetLabel(R.string.robot_size_large, 160))
        assertOnlyPresetSelected(UserPreferences.ROBOT_LARGE)

        composeRule.onNodeWithTag(robotSizePresetTag(UserPreferences.ROBOT_SMALL)).performClick()
        label().assertTextEquals(expectedPresetLabel(R.string.robot_size_small, 80))
        assertOnlyPresetSelected(UserPreferences.ROBOT_SMALL)
    }
}
