package com.harputoglu.orhun.ui

import android.content.Context
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.Button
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
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.ui.theme.OrhunTheme
import com.harputoglu.orhun.util.AppLocale
import com.harputoglu.orhun.util.DeviceUtil
import com.harputoglu.orhun.util.IncognitoManager
import com.harputoglu.orhun.util.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Interface complète : notes, contacts, rédaction, IA, outils, profils, automatisations,
 * notifications, paramètres. Adaptative : tiroir + barre inférieure sur smartphone,
 * rail latéral permanent sur tablette / TV (largeur >= 600 dp), bandeau d'accueil et
 * conteneur centré (<= 1200 dp) sur très grand écran (>= 900 dp).
 * Ouverte par un double-tap sur le robot ou depuis le menu rapide.
 */
class HomeActivity : ComponentActivity() {

    companion object {
        const val EXTRA_TAB = "TAB"
        const val EXTRA_NEW_NOTE = "NEW_NOTE"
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

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialTab = intent.getStringExtra(EXTRA_TAB) ?: TAB_NOTES
        val openNewNote = intent.getBooleanExtra(EXTRA_NEW_NOTE, false)
        val focusPermissions = intent.getBooleanExtra(EXTRA_FOCUS_PERMISSIONS, false)
        val openImagePicker = intent.getBooleanExtra(EXTRA_OPEN_IMAGE_PICKER, false)

        setContent {
            val prefs = remember { UserPreferences(this) }
            LocalizedApp(uiLanguage = prefs.uiLanguage) {
            var tab by rememberSaveable { mutableStateOf(initialTab) }
            var newNotePending by rememberSaveable { mutableStateOf(openNewNote) }
            var theme by remember { mutableStateOf(prefs.appTheme) }
            var imagePickerPending by rememberSaveable { mutableStateOf(openImagePicker) }
            var incognito by remember { mutableStateOf(prefs.incognito) }
            val incognitoFlow by IncognitoManager.active.collectAsState()
            var askExitIncognito by remember { mutableStateOf(false) }
            var childBlocked by remember { mutableStateOf(false) }
            val drawerState = rememberDrawerState(DrawerValue.Closed)
            val scope = rememberCoroutineScope()

            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) {
                    runCatching { ProfileStore.ensureDefault(prefs) }
                }
                IncognitoManager.sync(prefs)
                incognito = prefs.incognito
            }
            // L'état observable suit aussi les changements faits ailleurs (scénarios, changement de profil).
            LaunchedEffect(incognitoFlow) {
                incognito = incognitoFlow
            }
            LaunchedEffect(tab) {
                incognito = prefs.incognito
                IncognitoManager.touch(prefs)
                // Un changement de profil (ex. Enfant -> Principal) lève le blocage.
                if (childBlocked) {
                    val stillBlocked = withContext(Dispatchers.IO) {
                        runCatching { ProfileStore.activeChildLimitReached(prefs) }.getOrDefault(false)
                    }
                    if (!stillBlocked) childBlocked = false
                }
            }
            // Fermeture automatique du mode incognito après inactivité.
            LaunchedEffect(incognito) {
                while (incognito) {
                    delay(30_000)
                    val closed = withContext(Dispatchers.IO) { runCatching { IncognitoManager.autoCloseIfIdle(prefs) }.getOrDefault(false) }
                    if (closed) incognito = false
                }
            }
            // Profil Enfant : compteur de temps d'écran quotidien (1 minute par palier).
            LaunchedEffect(Unit) {
                while (true) {
                    val blocked = withContext(Dispatchers.IO) {
                        runCatching {
                            if (ProfileStore.isChildRestricted(prefs)) {
                                ProfileStore.addChildUsage(prefs, 1)
                                ProfileStore.activeChildLimitReached(prefs)
                            } else {
                                false
                            }
                        }.getOrDefault(false)
                    }
                    childBlocked = blocked
                    delay(60_000)
                }
            }

            // Luminosité de l'application (réglage dans Paramètres).
            var appBrightness by remember { mutableStateOf(prefs.screenBrightness) }
            DisposableEffect(Unit) {
                val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
                    if (key == "screen_brightness") appBrightness = sp.getFloat(key, 1f).coerceIn(0.3f, 1f)
                }
                prefs.prefs.registerOnSharedPreferenceChangeListener(listener)
                onDispose { prefs.prefs.unregisterOnSharedPreferenceChangeListener(listener) }
            }
            LaunchedEffect(appBrightness) {
                window.attributes = window.attributes.apply {
                    screenBrightness = if (appBrightness >= 0.99f) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    else appBrightness
                }
            }

            // Incognito : bloque les captures d'écran et l'aperçu dans les applications récentes.
            DisposableEffect(incognito) {
                if (incognito) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
            }

            // Sur Android TV, la touche Retour ramène à l'onglet Notes au lieu de quitter.
            BackHandler(enabled = tab != TAB_NOTES) {
                tab = TAB_NOTES
            }

            val darkTheme = when (theme) {
                UserPreferences.THEME_LIGHT -> false
                UserPreferences.THEME_DARK -> true
                else -> isSystemInDarkTheme()
            }
            val context = LocalContext.current
            val configuration = LocalConfiguration.current
            val isTelevision = remember(configuration.uiMode) { DeviceUtil.isAndroidTV(context) }

            val tvRailFocus = remember { FocusRequester() }
            // Sur TV, le focus revient sur l'onglet sélectionné à chaque changement d'onglet.
            LaunchedEffect(tab, isTelevision) {
                if (isTelevision) {
                    delay(80)
                    runCatching { tvRailFocus.requestFocus() }
                }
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

                    val selectTab: (String) -> Unit = { key -> tab = key }
                    val childGuardActive = childBlocked && tab != TAB_PROFILES

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val wide = maxWidth >= 600.dp
                        val dashboard = maxWidth >= 900.dp

                        // Bandeau d'accueil (grand écran) : nom de l'IA, profil actif, incognito.
                        val profileName by produceState(
                            initialValue = "",
                            key1 = prefs.activeProfileId,
                            key2 = tab
                        ) {
                            value = withContext(Dispatchers.IO) {
                                runCatching { ProfileStore.active(prefs).name }.getOrDefault("")
                            }
                        }

                        val page: @Composable (Modifier, Boolean) -> Unit = { modifier, showMenu ->
                            Scaffold(
                                modifier = modifier,
                                topBar = {
                                    Column {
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
                                                        if (prefs.incognitoLock && hasIncognitoLockCredential(prefs)) {
                                                            askExitIncognito = true
                                                        } else {
                                                            IncognitoManager.stop(prefs)
                                                            incognito = false
                                                        }
                                                    }) {
                                                        Text(
                                                            stringResource(R.string.home_incognito_exit),
                                                            color = MaterialTheme.colorScheme.onError
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            TopAppBar(
                                                title = { Text(stringResource(R.string.app_name)) },
                                                navigationIcon = {
                                                    if (showMenu) {
                                                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                                            Icon(
                                                                Icons.Default.Menu,
                                                                contentDescription = stringResource(R.string.home_menu)
                                                            )
                                                        }
                                                    }
                                                },
                                                actions = {
                                                    // Note rapide : ouvre directement une nouvelle note depuis n'importe quel onglet.
                                                    if (!childGuardActive && tab != TAB_NOTES) {
                                                        IconButton(onClick = {
                                                            newNotePending = true
                                                            tab = TAB_NOTES
                                                        }) {
                                                            Icon(
                                                                Icons.Default.Edit,
                                                                contentDescription = stringResource(R.string.tvx_action_quick_note)
                                                            )
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                        if (dashboard) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.tv2_dashboard_hi, prefs.aiName),
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (profileName.isNotBlank()) {
                                                        Text(
                                                            text = stringResource(R.string.tv2_dashboard_profile, profileName),
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    } else {
                                                        Spacer(modifier = Modifier.weight(1f))
                                                    }
                                                    if (incognito) {
                                                        Text(
                                                            text = stringResource(R.string.tv2_dashboard_incognito),
                                                            color = MaterialTheme.colorScheme.error,
                                                            fontWeight = FontWeight.Bold,
                                                            style = MaterialTheme.typography.bodySmall
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                },
                                bottomBar = {
                                    if (!wide) {
                                        NavigationBar {
                                            NavigationBarItem(
                                                selected = tab == TAB_NOTES,
                                                onClick = { selectTab(TAB_NOTES) },
                                                icon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                                label = { Text(stringResource(R.string.tab_notes), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall) }
                                            )
                                            NavigationBarItem(
                                                selected = tab == TAB_CONTACTS,
                                                onClick = { selectTab(TAB_CONTACTS) },
                                                icon = { Icon(Icons.Default.Person, contentDescription = null) },
                                                label = { Text(stringResource(R.string.tab_contacts), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall) }
                                            )
                                            NavigationBarItem(
                                                selected = tab == TAB_WRITER,
                                                onClick = { selectTab(TAB_WRITER) },
                                                icon = { Icon(Icons.Default.Description, contentDescription = null) },
                                                label = { Text(stringResource(R.string.tab_writer), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall) }
                                            )
                                            NavigationBarItem(
                                                selected = tab == TAB_AI,
                                                onClick = { selectTab(TAB_AI) },
                                                icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                                                label = { Text(stringResource(R.string.tab_ai), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall) }
                                            )
                                            NavigationBarItem(
                                                selected = tab == TAB_SETTINGS,
                                                onClick = { selectTab(TAB_SETTINGS) },
                                                icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                                label = { Text(stringResource(R.string.tab_settings), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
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
                                            .fillMaxWidth(),
                                        contentAlignment = Alignment.TopCenter
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .widthIn(max = 1200.dp)
                                                .fillMaxWidth()
                                                .fillMaxHeight()
                                        ) {
                                            when {
                                                childGuardActive -> ChildLimitBlocked(onOpenProfiles = { selectTab(TAB_PROFILES) })
                                                tab == TAB_NOTES -> NotesScreen(
                                                    startNewNote = newNotePending,
                                                    onNewNoteStarted = { newNotePending = false }
                                                )
                                                tab == TAB_CONTACTS -> ContactsScreen()
                                                tab == TAB_WRITER -> WriterScreen()
                                                tab == TAB_AI -> AssistantScreen()
                                                tab == TAB_TOOLS -> ToolsScreen()
                                                tab == TAB_PROFILES -> ProfileScreen()
                                                tab == TAB_AUTOMATION -> AutomationScreen()
                                                tab == TAB_NOTIFICATIONS -> NotificationsScreen()
                                                tab == TAB_SETTINGS -> SettingsScreen(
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
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (wide) {
                            // Tablette / TV / paysage : rail de navigation permanent à gauche.
                            Row(modifier = Modifier.fillMaxSize()) {
                                NavigationRail(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .width(if (isTelevision) 116.dp else 80.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.verticalScroll(rememberScrollState()),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        drawerItems.forEach { (key, label, icon) ->
                                            NavigationRailItem(
                                                selected = tab == key,
                                                onClick = { selectTab(key) },
                                                modifier = if (isTelevision && tab == key) {
                                                    Modifier.focusRequester(tvRailFocus)
                                                } else {
                                                    Modifier
                                                },
                                                icon = {
                                                    Icon(
                                                        icon,
                                                        contentDescription = stringResource(label)
                                                    )
                                                },
                                                label = {
                                                    Text(
                                                        text = stringResource(label),
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        style = if (isTelevision) {
                                                            MaterialTheme.typography.labelMedium
                                                        } else {
                                                            MaterialTheme.typography.labelSmall
                                                        }
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                                page(Modifier.weight(1f).fillMaxHeight(), false)
                            }
                        } else {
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
                                                    selectTab(key)
                                                    scope.launch { drawerState.close() }
                                                },
                                                icon = { Icon(icon, contentDescription = null) },
                                                modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
                                            )
                                        }
                                    }
                                }
                            ) {
                                page(Modifier.fillMaxSize(), true)
                            }
                        }
                    }

                    // Dialogue de sortie d'incognito (PIN / biométrie), au-dessus de tout.
                    if (incognito && askExitIncognito) {
                        IncognitoExitGate(
                            prefs = prefs,
                            onDismiss = { askExitIncognito = false },
                            onUnlocked = {
                                askExitIncognito = false
                                IncognitoManager.stop(prefs)
                                incognito = false
                            }
                        )
                    }
            }
            }
        }
    }
}

/** Écran de blocage du profil Enfant quand la limite quotidienne de temps d'écran est atteinte. */
@Composable
private fun ChildLimitBlocked(onOpenProfiles: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.tv2_child_block_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.tv2_child_block_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(onClick = onOpenProfiles) {
            Text(stringResource(R.string.tv2_child_block_profiles))
        }
    }
}
