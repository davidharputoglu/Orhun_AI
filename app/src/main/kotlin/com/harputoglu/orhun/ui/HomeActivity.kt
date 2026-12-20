package com.harputoglu.orhun.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.ui.theme.OrhunTheme
import com.harputoglu.orhun.util.IncognitoManager
import com.harputoglu.orhun.util.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Interface complète : notes, contacts, rédaction, IA, outils, profils, automatisations,
 * notifications, paramètres. Tiroir latéral (sidebar) + barre inférieure.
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
        const val TAB_TOOLS = "tools"
        const val TAB_PROFILES = "profiles"
        const val TAB_AUTOMATION = "automation"
        const val TAB_NOTIFICATIONS = "notifications"
        const val TAB_SETTINGS = "settings"
    }

    @OptIn(ExperimentalMaterial3Api::class)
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
            var incognito by remember { mutableStateOf(prefs.incognito) }
            val drawerState = rememberDrawerState(DrawerValue.Closed)
            val scope = rememberCoroutineScope()

            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) {
                    runCatching { ProfileStore.ensureDefault(prefs) }
                }
                incognito = prefs.incognito
            }
            LaunchedEffect(tab) {
                incognito = prefs.incognito
                IncognitoManager.touch(prefs)
            }
            // Fermeture automatique du mode incognito après inactivité.
            LaunchedEffect(incognito) {
                while (incognito) {
                    delay(30_000)
                    val closed = withContext(Dispatchers.IO) { runCatching { IncognitoManager.autoCloseIfIdle(prefs) }.getOrDefault(false) }
                    if (closed) incognito = false
                }
            }

            val darkTheme = when (theme) {
                UserPreferences.THEME_LIGHT -> false
                UserPreferences.THEME_DARK -> true
                else -> isSystemInDarkTheme()
            }

            OrhunTheme(darkTheme = darkTheme, dynamicColor = false) {
                val drawerItems: List<Triple<String, Int, ImageVector>> = listOf(
                    Triple(TAB_NOTES, R.string.tab_notes, Icons.Default.Edit),
                    Triple(TAB_CONTACTS, R.string.tab_contacts, Icons.Default.Person),
                    Triple(TAB_WRITER, R.string.tab_writer, Icons.Default.Description),
                    Triple(TAB_AI, R.string.tab_ai, Icons.Default.AutoAwesome),
                    Triple(TAB_TOOLS, R.string.home_tab_tools, Icons.Default.Build),
                    Triple(TAB_PROFILES, R.string.home_tab_profiles, Icons.Default.Person),
                    Triple(TAB_AUTOMATION, R.string.home_tab_automation, Icons.Default.Schedule),
                    Triple(TAB_NOTIFICATIONS, R.string.home_tab_notifications, Icons.Default.Notifications),
                    Triple(TAB_SETTINGS, R.string.tab_settings, Icons.Default.Settings)
                )

                ModalNavigationDrawer(
                    drawerState = drawerState,
                    drawerContent = {
                        ModalDrawerSheet {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(16.dp)
                            )
                            drawerItems.forEach { (key, label, icon) ->
                                NavigationDrawerItem(
                                    label = { Text(stringResource(label)) },
                                    selected = tab == key,
                                    onClick = {
                                        tab = key
                                        scope.launch { drawerState.close() }
                                    },
                                    icon = { Icon(icon, contentDescription = null) },
                                    modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                                )
                            }
                        }
                    }
                ) {
                    Scaffold(
                        topBar = {
                            if (incognito) {
                                Surface(color = MaterialTheme.colorScheme.error) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(R.string.home_incognito),
                                            color = MaterialTheme.colorScheme.onError,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = {
                                            IncognitoManager.stop(prefs)
                                            incognito = false
                                        }) {
                                            Text(stringResource(R.string.home_incognito_exit), color = MaterialTheme.colorScheme.onError)
                                        }
                                    }
                                }
                            } else {
                                TopAppBar(
                                    title = { Text(stringResource(R.string.app_name)) },
                                    navigationIcon = {
                                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                            Icon(Icons.Default.Menu, contentDescription = stringResource(R.string.home_menu))
                                        }
                                    }
                                )
                            }
                        },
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
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(padding)
                        ) {
                            if (prefs.oneHandMode) Spacer(modifier = Modifier.height(40.dp))
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            ) {
                                when (tab) {
                                    TAB_CONTACTS -> ContactsScreen()
                                    TAB_WRITER -> WriterScreen()
                                    TAB_AI -> AssistantScreen()
                                    TAB_TOOLS -> ToolsScreen()
                                    TAB_PROFILES -> ProfileScreen()
                                    TAB_AUTOMATION -> AutomationScreen()
                                    TAB_NOTIFICATIONS -> NotificationsScreen()
                                    TAB_SETTINGS -> SettingsScreen(
                                        theme = theme,
                                        onThemeSelected = {
                                            theme = it
                                            prefs.appTheme = it
                                        },
                                        focusPermissions = focusPermissions,
                                        openImagePicker = imagePickerPending,
                                        onImagePickerConsumed = { imagePickerPending = false },
                                        onClose = { tab = TAB_NOTES },
                                        onOpenProfiles = { tab = TAB_PROFILES }
                                    )

                                    else -> NotesScreen()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
