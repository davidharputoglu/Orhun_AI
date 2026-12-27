package com.harputoglu.orhun.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.VoskCatalog
import com.harputoglu.orhun.ai.VoskEngine
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.OverlayService
import com.harputoglu.orhun.service.WakeWordService
import com.harputoglu.orhun.ui.theme.OrhunTheme
import com.harputoglu.orhun.ui.tv.TvHomeActivity
import com.harputoglu.orhun.util.AppLocale
import com.harputoglu.orhun.util.DeviceUtil
import com.harputoglu.orhun.util.Fonts
import com.harputoglu.orhun.util.MessageSender
import com.harputoglu.orhun.util.PermissionUtil
import com.harputoglu.orhun.util.PreferredApps
import com.harputoglu.orhun.util.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class OnboardingActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            OnboardingScreen(onFinished = { finish() })
        }
    }
}

private const val STEP_COUNT = 29

@Composable
private fun OnboardingScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }

    var step by rememberSaveable { mutableIntStateOf(0) }
    var aiName by rememberSaveable { mutableStateOf(prefs.aiName) }
    var personality by rememberSaveable { mutableStateOf(prefs.aiPersonality) }
    var language by rememberSaveable { mutableStateOf(prefs.uiLanguage) }
    var theme by rememberSaveable { mutableStateOf(prefs.appTheme) }
    var internetMode by rememberSaveable { mutableStateOf(prefs.internetMode) }
    var accepted by rememberSaveable { mutableStateOf(false) }
    var styleConsent by rememberSaveable { mutableStateOf(prefs.styleLearningEnabled) }
    var wakeWord by rememberSaveable { mutableStateOf(prefs.wakeWord.ifBlank { prefs.aiName }) }
    var fontChoice by rememberSaveable { mutableStateOf(Fonts.normalize(prefs.fontChoice)) }
    var appellations by rememberSaveable { mutableStateOf(prefs.aiAppellations) }
    var preferredApp by rememberSaveable {
        val saved = PreferredApps.messageApp(prefs)
        mutableStateOf(if (MessageSender.isInstalled(context, saved)) saved else PreferredApps.SMS)
    }
    var contactLearning by rememberSaveable { mutableStateOf(prefs.contactLearningEnabled) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var finishing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshKey++ }
    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { refreshKey++ }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshKey++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val darkTheme = when (theme) {
        UserPreferences.THEME_LIGHT -> false
        UserPreferences.THEME_DARK -> true
        else -> isSystemInDarkTheme()
    }

    LocalizedApp(uiLanguage = language) {
    OrhunTheme(darkTheme = darkTheme, dynamicColor = false) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                Text(
                    text = stringResource(R.string.onboarding_step, step + 1, STEP_COUNT),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (step + 1).toFloat() / STEP_COUNT },
                    modifier = Modifier.fillMaxWidth()
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 20.dp)
                ) {
                    when (step) {
                        0 -> WelcomeStep(
                            title = stringResource(R.string.onboarding_welcome_title),
                            text = stringResource(R.string.onboarding_welcome_text)
                        )

                        1 -> WelcomeStep(
                            title = stringResource(R.string.onboarding_privacy_title),
                            text = stringResource(R.string.onboarding_privacy_text)
                        )

                        2 -> WelcomeStep(
                            title = stringResource(R.string.onboarding_device_title),
                            text = stringResource(R.string.onboarding_device_text)
                        )

                        3 -> LanguageStep(
                            selected = language,
                            onSelect = { language = it }
                        )

                        4 -> FontStep(
                            selected = fontChoice,
                            onSelect = { fontChoice = it }
                        )

                        5 -> AiIdentityStep(
                            aiName = aiName,
                            onNameChange = { newName ->
                                val clean = newName.take(24)
                                // Le nom de l'IA sert aussi de mot d'activation par défaut.
                                if (wakeWord.isBlank() || wakeWord == aiName) wakeWord = clean
                                aiName = clean
                            },
                            appellations = appellations,
                            onAppellationsChange = { appellations = it.take(200) },
                            personality = personality,
                            onPersonalityChange = { personality = it }
                        )

                        6 -> ThemeStep(
                            selected = theme,
                            onSelect = { theme = it }
                        )

                        7 -> InternetStep(
                            selected = internetMode,
                            onSelect = { internetMode = it }
                        )

                        8 -> {
                            // refreshKey force la relecture de l'état des permissions
                            refreshKey
                            PermissionsStep(
                                onRequestPermission = { permission ->
                                    permissionLauncher.launch(permission)
                                },
                                onOpenSettings = { intent -> settingsLauncher.launch(intent) }
                            )
                        }

                        9 -> {
                            refreshKey
                            OverlayStep(
                                onOpenSettings = { intent -> settingsLauncher.launch(intent) }
                            )
                        }

                        10 -> TutorialPage(
                            title = stringResource(R.string.sec2_onboard_app_control_title),
                            text = stringResource(R.string.sec2_onboard_app_control_text)
                        )

                        11 -> PreferredAppsStep(
                            selected = preferredApp,
                            onSelect = { preferredApp = it }
                        )

                        12 -> StyleConsentStep(
                            accepted = styleConsent,
                            onAcceptedChange = { styleConsent = it }
                        )

                        13 -> ContactLearningStep(
                            accepted = contactLearning,
                            onAcceptedChange = { contactLearning = it }
                        )

                        14 -> WakeStep(
                            value = wakeWord,
                            onValueChange = { wakeWord = it.take(60) }
                        )

                        15 -> TutorialPage(
                            title = stringResource(R.string.sec2_onboard_voice_title),
                            text = stringResource(R.string.sec2_onboard_voice_text)
                        )

                        16 -> TutorialPage(
                            title = stringResource(R.string.sec2_onboard_tut_app_control_title),
                            text = stringResource(R.string.sec2_onboard_tut_app_control_text)
                        )

                        17 -> TutorialPage(
                            title = stringResource(R.string.sec2_onboard_tut_internet_title),
                            text = stringResource(R.string.sec2_onboard_tut_internet_text)
                        )

                        18 -> TutorialPage(
                            title = stringResource(R.string.sec2_onboard_tut_writing_title),
                            text = stringResource(R.string.sec2_onboard_tut_writing_text)
                        )

                        19 -> TutorialPage(
                            title = stringResource(R.string.sec2_onboard_tut_forms_title),
                            text = stringResource(R.string.sec2_onboard_tut_forms_text)
                        )

                        20 -> TutorialPage(
                            title = stringResource(R.string.sec2_onboard_tut_style_title),
                            text = stringResource(R.string.sec2_onboard_tut_style_text)
                        )

                        21 -> TutorialPage(
                            title = stringResource(R.string.sec2_onboard_tut_contacts_title),
                            text = stringResource(R.string.sec2_onboard_tut_contacts_text)
                        )

                        22 -> TutorialPage(
                            title = stringResource(R.string.sec2_onboard_tut_preferred_title),
                            text = stringResource(R.string.sec2_onboard_tut_preferred_text)
                        )

                        23 -> TutorialPage(
                            title = stringResource(R.string.sec2_onboard_tut_notes_title),
                            text = stringResource(R.string.sec2_onboard_tut_notes_text)
                        )

                        24 -> TutorialPage(
                            title = stringResource(R.string.sec2_onboard_tut_storage_title),
                            text = stringResource(R.string.sec2_onboard_tut_storage_text)
                        )

                        25 -> TutorialPage(
                            title = stringResource(R.string.sec2_onboard_profile_title),
                            text = stringResource(R.string.sec2_onboard_profile_text)
                        )

                        26 -> {
                            refreshKey
                            DeviceStep()
                        }

                        27 -> LegalStep(
                            accepted = accepted,
                            onAcceptedChange = { accepted = it }
                        )

                        else -> TutorialPage(
                            title = stringResource(R.string.sec2_onboard_ready_title),
                            text = stringResource(R.string.sec2_onboard_ready_text)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (step > 0) {
                        OutlinedButton(onClick = { step-- }) {
                            Text(stringResource(R.string.action_back))
                        }
                    } else {
                        Spacer(modifier = Modifier.size(1.dp))
                    }

                    if (step < STEP_COUNT - 1) {
                        Button(
                            onClick = { step++ },
                            // L'etape legale (index 27) exige la case cochee pour continuer.
                            enabled = (step != 3 || language.isNotBlank()) && (step != 27 || accepted)
                        ) {
                            Text(stringResource(R.string.action_next))
                        }
                    } else {
                        Button(
                            onClick = {
                                if (finishing) return@Button
                                finishing = true
                                prefs.aiName = aiName.ifBlank { "Orhun" }
                                prefs.aiPersonality = personality
                                prefs.uiLanguage = language
                                prefs.appTheme = theme
                                prefs.internetMode = internetMode
                                prefs.styleLearningEnabled = styleConsent
                                val wakeText = wakeWord.trim()
                                prefs.wakeWord = wakeText
                                prefs.fontChoice = Fonts.normalize(fontChoice)
                                prefs.aiAppellations = appellations.trim()
                                val chosenApp = PreferredApps.normalizeMessageApp(preferredApp)
                                prefs.preferredMessageApp = if (MessageSender.isInstalled(context, chosenApp)) chosenApp else PreferredApps.SMS
                                prefs.contactLearningEnabled = contactLearning
                                prefs.onboardingDone = true
                                // Le profil principal est créé au démarrage avec les anciennes valeurs :
                                // on le met à jour avec les choix de l'onboarding avant d'ouvrir l'accueil.
                                scope.launch {
                                    withContext(Dispatchers.IO) {
                                        runCatching {
                                            ProfileStore.ensureDefault(prefs)
                                            val main = ProfileStore.list().firstOrNull { it.kind == ProfileStore.KIND_MAIN }
                                            if (main != null) ProfileStore.saveCurrentSettings(prefs, main)
                                        }
                                    }
                                    // Mot d'activation : on l'active si le micro est autorisé et que le modèle
                                    // vocal peut être utilisé ou téléchargé (sinon le service ne peut pas écouter).
                                    if (wakeText.isNotBlank() &&
                                        PermissionUtil.hasPermission(context, Manifest.permission.RECORD_AUDIO)
                                    ) {
                                        prefs.wakeWordEnabled = true
                                        if (VoskEngine.installedForLanguage(context, language) == null) {
                                            val model = VoskCatalog.forLanguage(language)
                                                ?: VoskCatalog.forLanguage("en")
                                            if (model != null) VoskEngine.download(context, model)
                                        }
                                    } else {
                                        prefs.wakeWordEnabled = false
                                    }
                                    if (DeviceUtil.isAndroidTV(context)) {
                                        runCatching {
                                            context.startActivity(
                                                Intent(context, TvHomeActivity::class.java)
                                            )
                                        }
                                    } else if (PermissionUtil.hasOverlay(context)) {
                                        runCatching {
                                            context.startForegroundService(
                                                Intent(context, OverlayService::class.java)
                                            )
                                        }
                                        if (prefs.wakeWordEnabled &&
                                            VoskEngine.installedForLanguage(context, language) != null
                                        ) {
                                            runCatching { WakeWordService.start(context) }
                                        }
                                    } else {
                                        // Sans la permission d'affichage par-dessus les autres applis,
                                        // le service flottant planterait : on ouvre l'accueil sur les permissions.
                                        runCatching {
                                            context.startActivity(
                                                Intent(context, HomeActivity::class.java)
                                                    .putExtra(HomeActivity.EXTRA_TAB, HomeActivity.TAB_SETTINGS)
                                                    .putExtra(HomeActivity.EXTRA_FOCUS_PERMISSIONS, true)
                                            )
                                        }
                                    }
                                    onFinished()
                                }
                            },
                            enabled = !finishing
                        ) {
                            Text(stringResource(R.string.action_finish))
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun WelcomeStep(title: String, text: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            painter = painterResource(R.drawable.robot_default),
            contentDescription = null,
            modifier = Modifier.size(140.dp)
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(text = text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun LanguageStep(selected: String, onSelect: (String) -> Unit) {
    Column {
        StepTitle(
            title = stringResource(R.string.onboarding_language_title),
            text = stringResource(R.string.onboarding_language_text)
        )
        LanguagePicker(selected = selected, onSelect = onSelect)
    }
}

@Composable
private fun FontStep(selected: String, onSelect: (String) -> Unit) {
    Column {
        StepTitle(
            title = stringResource(R.string.sec2_onboard_font_title),
            text = stringResource(R.string.sec2_onboard_font_text)
        )
        ChipRow {
            Fonts.OPTIONS.forEach { option ->
                FilterChip(
                    selected = selected == option.id,
                    onClick = { onSelect(option.id) },
                    label = { Text(if (option.labelRes != 0) stringResource(option.labelRes) else option.label) }
                )
            }
        }
    }
}

@Composable
private fun OverlayStep(onOpenSettings: (Intent) -> Unit) {
    val context = LocalContext.current
    Column {
        StepTitle(
            title = stringResource(R.string.sec2_onboard_overlay_title),
            text = stringResource(R.string.sec2_onboard_overlay_text)
        )
        InfoLine(
            label = stringResource(R.string.permission_overlay),
            value = stringResource(
                if (PermissionUtil.hasOverlay(context)) R.string.state_granted else R.string.state_denied
            )
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                onOpenSettings(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }
        ) {
            Text(stringResource(R.string.sec2_onboard_overlay_button))
        }
    }
}

@Composable
private fun TutorialPage(title: String, text: String) {
    Column {
        StepTitle(title = title, text = text)
    }
}

@Composable
private fun PreferredAppsStep(selected: String, onSelect: (String) -> Unit) {
    val context = LocalContext.current
    Column {
        StepTitle(
            title = stringResource(R.string.sec2_onboard_preferred_apps_title),
            text = stringResource(R.string.sec2_onboard_preferred_apps_text)
        )
        ChipRow {
            PreferredApps.MESSAGE_APPS.forEach { app ->
                val installed = remember(app) { MessageSender.isInstalled(context, app) }
                val label = stringResource(appLabelRes(app))
                FilterChip(
                    selected = selected == app,
                    enabled = installed,
                    onClick = { if (installed) onSelect(app) },
                    label = {
                        Text(
                            if (installed) label
                            else stringResource(R.string.apps_extra_label_not_installed, label)
                        )
                    }
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.apps_extra_not_installed_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ContactLearningStep(accepted: Boolean, onAcceptedChange: (Boolean) -> Unit) {
    Column {
        StepTitle(
            title = stringResource(R.string.sec2_onboard_contact_learning_title),
            text = stringResource(R.string.sec2_onboard_contact_learning_text)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = accepted, onCheckedChange = onAcceptedChange)
            Text(
                text = stringResource(R.string.sec2_onboard_contact_learning_accept),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun AiIdentityStep(
    aiName: String,
    onNameChange: (String) -> Unit,
    appellations: String,
    onAppellationsChange: (String) -> Unit,
    personality: String,
    onPersonalityChange: (String) -> Unit
) {
    Column {
        StepTitle(
            title = stringResource(R.string.onboarding_ai_title),
            text = stringResource(R.string.onboarding_ai_text)
        )
        OutlinedTextField(
            value = aiName,
            onValueChange = onNameChange,
            label = { Text(stringResource(R.string.onboarding_ai_name_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = appellations,
            onValueChange = onAppellationsChange,
            label = { Text(stringResource(R.string.sec2_onboard_appellations_label)) },
            placeholder = { Text(stringResource(R.string.sec2_onboard_appellations_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.onboarding_ai_personality_label),
            style = MaterialTheme.typography.titleSmall
        )
        Spacer(modifier = Modifier.height(8.dp))
        ChipRow {
            UserPreferences.PERSONALITIES.forEach { key ->
                FilterChip(
                    selected = personality == key,
                    onClick = { onPersonalityChange(key) },
                    label = { Text(personalityLabel(key)) }
                )
            }
        }
    }
}

@Composable
private fun ThemeStep(selected: String, onSelect: (String) -> Unit) {
    Column {
        StepTitle(title = stringResource(R.string.onboarding_theme_title), text = "")
        ChipRow {
            FilterChip(
                selected = selected == UserPreferences.THEME_SYSTEM,
                onClick = { onSelect(UserPreferences.THEME_SYSTEM) },
                label = { Text(stringResource(R.string.settings_theme_system)) }
            )
            FilterChip(
                selected = selected == UserPreferences.THEME_LIGHT,
                onClick = { onSelect(UserPreferences.THEME_LIGHT) },
                label = { Text(stringResource(R.string.settings_theme_light)) }
            )
            FilterChip(
                selected = selected == UserPreferences.THEME_DARK,
                onClick = { onSelect(UserPreferences.THEME_DARK) },
                label = { Text(stringResource(R.string.settings_theme_dark)) }
            )
        }
    }
}

@Composable
private fun InternetStep(selected: String, onSelect: (String) -> Unit) {
    Column {
        StepTitle(
            title = stringResource(R.string.onboarding_internet_title),
            text = stringResource(R.string.onboarding_internet_text)
        )
        ChipRow {
            InternetChip(UserPreferences.INTERNET_OFFLINE, selected, onSelect)
            InternetChip(UserPreferences.INTERNET_ON_DEMAND, selected, onSelect)
            InternetChip(UserPreferences.INTERNET_ALWAYS, selected, onSelect)
            InternetChip(UserPreferences.INTERNET_ASK, selected, onSelect)
        }
    }
}

@Composable
private fun InternetChip(value: String, selected: String, onSelect: (String) -> Unit) {
    FilterChip(
        selected = selected == value,
        onClick = { onSelect(value) },
        label = { Text(internetLabel(value)) }
    )
}

@Composable
private fun PermissionsStep(
    onRequestPermission: (String) -> Unit,
    onOpenSettings: (Intent) -> Unit
) {
    val context = LocalContext.current
    Column {
        StepTitle(
            title = stringResource(R.string.onboarding_permissions_title),
            text = stringResource(R.string.onboarding_permissions_text)
        )
        PermissionRow(
            label = stringResource(R.string.permission_overlay),
            granted = PermissionUtil.hasOverlay(context),
            onRequest = {
                onOpenSettings(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }
        )
        PermissionRow(
            label = stringResource(R.string.permission_notifications),
            granted = PermissionUtil.notificationsGranted(context),
            onRequest = { onRequestPermission(Manifest.permission.POST_NOTIFICATIONS) }
        )
        PermissionRow(
            label = stringResource(R.string.permission_microphone),
            granted = PermissionUtil.hasPermission(context, Manifest.permission.RECORD_AUDIO),
            onRequest = { onRequestPermission(Manifest.permission.RECORD_AUDIO) }
        )
        PermissionRow(
            label = stringResource(R.string.permission_contacts),
            granted = PermissionUtil.hasPermission(context, Manifest.permission.READ_CONTACTS),
            onRequest = { onRequestPermission(Manifest.permission.READ_CONTACTS) }
        )
        PermissionRow(
            label = stringResource(R.string.permission_accessibility),
            granted = PermissionUtil.isAccessibilityEnabled(context),
            onRequest = { onOpenSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        )
    }
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, onRequest: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = stringResource(
                    if (granted) R.string.state_granted else R.string.state_denied
                ),
                style = MaterialTheme.typography.labelSmall,
                color = if (granted) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error
            )
        }
        if (granted) {
            Icon(
                Icons.Default.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        } else {
            OutlinedButton(onClick = onRequest) {
                Text(stringResource(R.string.action_authorize))
            }
        }
    }
}

@Composable
private fun DeviceStep() {
    val context = LocalContext.current
    Column {
        StepTitle(
            title = stringResource(R.string.onboarding_device_detect_title),
            text = stringResource(R.string.onboarding_device_detect_text)
        )
        InfoLine(
            label = stringResource(R.string.onboarding_device_type_label),
            value = DeviceUtil.getDeviceType(context)
        )
        InfoLine(
            label = stringResource(R.string.onboarding_storage_label),
            value = stringResource(R.string.onboarding_storage_value, PermissionUtil.freeStorageGb(context))
        )
        InfoLine(
            label = stringResource(R.string.onboarding_sdcard_label),
            value = stringResource(
                if (PermissionUtil.hasSdCard(context)) R.string.onboarding_sdcard_detected
                else R.string.onboarding_sdcard_absent
            )
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.onboarding_sdcard_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun StyleConsentStep(accepted: Boolean, onAcceptedChange: (Boolean) -> Unit) {
    Column {
        StepTitle(
            title = stringResource(R.string.onboarding_style_title),
            text = stringResource(R.string.onboarding_style_text)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = accepted, onCheckedChange = onAcceptedChange)
            Text(
                text = stringResource(R.string.onboarding_style_accept),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun WakeStep(value: String, onValueChange: (String) -> Unit) {
    Column {
        StepTitle(
            title = stringResource(R.string.onboarding_wake_title),
            text = stringResource(R.string.onboarding_wake_text)
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(stringResource(R.string.onboarding_wake_hint)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun LegalStep(accepted: Boolean, onAcceptedChange: (Boolean) -> Unit) {
    Column {
        Text(
            text = stringResource(R.string.onboarding_legal_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(12.dp))
        // Case à cocher placée avant le texte : sur TV, le texte long poussait la
        // case hors écran et la validation restait inaccessible à la télécommande.
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = accepted, onCheckedChange = onAcceptedChange)
            Text(
                text = stringResource(R.string.onboarding_legal_accept),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.onboarding_legal_text),
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

@Composable
private fun StepTitle(title: String, text: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary
    )
    if (text.isNotBlank()) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(text = text, style = MaterialTheme.typography.bodyLarge)
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        content()
    }
}

@Composable
fun personalityLabel(key: String): String = stringResource(
    when (key) {
        UserPreferences.PERSONALITY_PRO -> R.string.personality_pro
        UserPreferences.PERSONALITY_HUMOR -> R.string.personality_humor
        UserPreferences.PERSONALITY_COACH -> R.string.personality_coach
        UserPreferences.PERSONALITY_EXPERT -> R.string.personality_expert
        UserPreferences.PERSONALITY_MINIMAL -> R.string.personality_minimal
        UserPreferences.PERSONALITY_TEACHER -> R.string.personality_teacher
        UserPreferences.PERSONALITY_EMPATHETIC -> R.string.personality_empathetic
        UserPreferences.PERSONALITY_CREATIVE -> R.string.personality_creative
        else -> R.string.personality_friend
    }
)

@Composable
fun internetLabel(key: String): String = stringResource(
    when (key) {
        UserPreferences.INTERNET_ON_DEMAND -> R.string.internet_on_demand
        UserPreferences.INTERNET_ALWAYS -> R.string.internet_always
        UserPreferences.INTERNET_ASK -> R.string.internet_ask
        else -> R.string.internet_offline
    }
)
