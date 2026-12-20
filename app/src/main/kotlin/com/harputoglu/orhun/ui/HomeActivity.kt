package com.harputoglu.orhun.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.ui.theme.OrhunTheme

/**
 * Interface complète : bloc-notes, contacts, rédaction, paramètres.
 * Ouverte par un double-tap sur le robot ou depuis le menu rapide.
 */
class HomeActivity : ComponentActivity() {

    companion object {
        const val EXTRA_TAB = "TAB"
        const val EXTRA_FOCUS_PERMISSIONS = "FOCUS_PERMISSIONS"
        const val EXTRA_OPEN_IMAGE_PICKER = "OPEN_IMAGE_PICKER"

        const val TAB_NOTES = "notes"
        const val TAB_CONTACTS = "contacts"
        const val TAB_WRITER = "writer"
        const val TAB_AI = "ai"
        const val TAB_SETTINGS = "settings"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialTab = intent.getStringExtra(EXTRA_TAB) ?: TAB_NOTES
        val focusPermissions = intent.getBooleanExtra(EXTRA_FOCUS_PERMISSIONS, false)
        val openImagePicker = intent.getBooleanExtra(EXTRA_OPEN_IMAGE_PICKER, false)

        setContent {
            val prefs = remember { UserPreferences(this) }
            var tab by rememberSaveable { mutableStateOf(initialTab) }
            var theme by remember { mutableStateOf(prefs.appTheme) }
            var imagePickerPending by rememberSaveable { mutableStateOf(openImagePicker) }

            val darkTheme = when (theme) {
                UserPreferences.THEME_LIGHT -> false
                UserPreferences.THEME_DARK -> true
                else -> isSystemInDarkTheme()
            }

            OrhunTheme(darkTheme = darkTheme, dynamicColor = false) {
                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = tab == TAB_NOTES,
                                onClick = { tab = TAB_NOTES },
                                icon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                label = { Text(stringResource(R.string.tab_notes)) }
                            )
                            NavigationBarItem(
                                selected = tab == TAB_CONTACTS,
                                onClick = { tab = TAB_CONTACTS },
                                icon = { Icon(Icons.Default.Person, contentDescription = null) },
                                label = { Text(stringResource(R.string.tab_contacts)) }
                            )
                            NavigationBarItem(
                                selected = tab == TAB_WRITER,
                                onClick = { tab = TAB_WRITER },
                                icon = { Icon(Icons.Default.Description, contentDescription = null) },
                                label = { Text(stringResource(R.string.tab_writer)) }
                            )
                            NavigationBarItem(
                                selected = tab == TAB_AI,
                                onClick = { tab = TAB_AI },
                                icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                                label = { Text(stringResource(R.string.tab_ai)) }
                            )
                            NavigationBarItem(
                                selected = tab == TAB_SETTINGS,
                                onClick = { tab = TAB_SETTINGS },
                                icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                label = { Text(stringResource(R.string.tab_settings)) }
                            )
                        }
                    }
                ) { padding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(padding)
                    ) {
                        when (tab) {
                            TAB_CONTACTS -> ContactsScreen()
                            TAB_WRITER -> WriterScreen()
                            TAB_AI -> AssistantScreen()
                            TAB_SETTINGS -> SettingsScreen(
                                theme = theme,
                                onThemeSelected = {
                                    theme = it
                                    prefs.appTheme = it
                                },
                                focusPermissions = focusPermissions,
                                openImagePicker = imagePickerPending,
                                onImagePickerConsumed = { imagePickerPending = false },
                                onClose = { tab = TAB_NOTES }
                            )

                            else -> NotesScreen()
                        }
                    }
                }
            }
        }
    }
}
