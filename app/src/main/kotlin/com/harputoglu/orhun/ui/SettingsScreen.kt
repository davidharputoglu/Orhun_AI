package com.harputoglu.orhun.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.harputoglu.orhun.ui.tv.tvSliderKeys
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ai.OnlineLlm
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.OrhunNotificationListener
import com.harputoglu.orhun.service.OrhunVolumePanel
import com.harputoglu.orhun.service.OverlayService
import com.harputoglu.orhun.util.AvatarCatalog
import com.harputoglu.orhun.util.IncognitoWriteGate
import com.harputoglu.orhun.util.ProfileStore
import com.harputoglu.orhun.service.SyncDiscovery
import com.harputoglu.orhun.service.SyncManager
import com.harputoglu.orhun.util.PermissionUtil
import com.harputoglu.orhun.util.SyncProtocol
import com.harputoglu.orhun.util.VolumePanelMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private fun copyRobotImage(context: Context, uri: Uri): File? = try {
    val dir = File(context.filesDir, "robot")
    dir.mkdirs()
    dir.listFiles()?.forEach { it.delete() }
    val dest = File(dir, "robot_${System.currentTimeMillis()}.img")
    context.contentResolver.openInputStream(uri)?.use { input ->
        dest.outputStream().use { output -> input.copyTo(output) }
    }
    if (dest.length() > 0) dest else null
} catch (e: Exception) {
    null
}

@Composable
fun SettingsScreen(
    theme: String,
    onThemeSelected: (String) -> Unit,
    focusPermissions: Boolean = false,
    openImagePicker: Boolean = false,
    onImagePickerConsumed: () -> Unit = {},
    onClose: () -> Unit = {},
    onOpenProfiles: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()
    val discoveredDevices by SyncDiscovery.devices.collectAsState()
    val discovering by SyncDiscovery.searching.collectAsState()
    DisposableEffect(Unit) {
        onDispose { SyncDiscovery.stop() }
    }
    val scrollState = rememberScrollState()
    fun blocked(): Boolean = IncognitoWriteGate.blocks(context, prefs)

    var aiName by remember { mutableStateOf(prefs.aiName) }
    var personality by remember { mutableStateOf(prefs.aiPersonality) }
    var language by remember { mutableStateOf(prefs.uiLanguage) }
    var internetMode by remember { mutableStateOf(prefs.internetMode) }
    var robotSize by remember { mutableStateOf(prefs.robotSize) }
    var robotSizeDp by remember { mutableIntStateOf(prefs.robotSizeDp) }
    var robotOpacity by remember { mutableStateOf(prefs.robotOpacity) }
    var robotSnap by remember { mutableStateOf(prefs.robotSnapToEdge) }
    var orhunVolumePanel by remember { mutableStateOf(prefs.orhunVolumePanelEnabled) }
    var orhunVolumeKeys by remember { mutableStateOf(prefs.orhunVolumePanelCaptureKeys) }
    var orhunVolumeTimeout by remember { mutableIntStateOf(prefs.orhunVolumePanelTimeoutSec) }
    var orhunVolumePosition by remember { mutableStateOf(prefs.orhunVolumePanelPosition) }
    var orhunVolumeScale by remember { mutableIntStateOf(prefs.orhunVolumePanelScale) }
    var orhunVolumeStep by remember { mutableIntStateOf(prefs.orhunVolumePanelStep) }
    var robotImagePath by remember { mutableStateOf(prefs.robotImagePath) }
    var robotAvatar by remember { mutableStateOf(AvatarCatalog.normalize(prefs.aiAvatar)) }
    var preferredMessageApp by remember { mutableStateOf(prefs.preferredMessageApp) }
    var confirmBeforeAction by remember { mutableStateOf(prefs.confirmBeforeAction) }
    var contactLearning by remember { mutableStateOf(prefs.contactLearningEnabled) }
    var syncToken by remember { mutableStateOf(prefs.syncToken) }
    var syncEnabled by remember { mutableStateOf(prefs.syncEnabled) }
    var speakReplies by remember { mutableStateOf(prefs.speakReplies) }
    var voiceRate by remember { mutableStateOf(prefs.voiceRate) }
    var voicePitch by remember { mutableStateOf(prefs.voicePitch) }
    var aiAppellations by remember { mutableStateOf(prefs.aiAppellations) }
    var aiTemperature by remember { mutableStateOf(prefs.aiTemperature) }
    var aiMaxTokensText by remember { mutableStateOf(prefs.aiMaxTokens.toString()) }
    var brightness by remember { mutableStateOf(prefs.screenBrightness) }
    var dataLimitText by remember { mutableStateOf(prefs.internetDataLimitMb.toString()) }
    var notifyInternet by remember { mutableStateOf(prefs.notifyInternet) }
    var notifyAppControl by remember { mutableStateOf(prefs.notifyAppControl) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var showAccounts by remember { mutableStateOf(false) }
    var showVoiceDiagnostic by remember { mutableStateOf(false) }
    var accountsVersion by remember { mutableIntStateOf(0) }
    val accounts = remember(accountsVersion) { OnlineLlm.loadServices(context) }
    val selectedAccount = remember(accountsVersion) { OnlineLlm.selectedServiceId(context) }
    val accountLabel = if (
        selectedAccount == OnlineLlm.AUTO_ID || selectedAccount.isBlank() ||
        accounts.none { it.id == selectedAccount }
    ) {
        stringResource(R.string.online_auto)
    } else {
        accounts.firstOrNull { it.id == selectedAccount }?.label ?: stringResource(R.string.online_auto)
    }

    fun applyRobotSizeDp(value: Int) {
        val v = value.coerceIn(UserPreferences.ROBOT_MIN_DP, UserPreferences.ROBOT_MAX_DP)
        robotSizeDp = v
        prefs.robotSizeDp = v
    }

    LaunchedEffect(Unit) {
        if (prefs.syncEnabled && !SyncManager.isRunning()) SyncManager.start(context)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshKey++ }
    val settingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { refreshKey++ }
    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            if (!blocked()) {
                scope.launch {
                    val saved = withContext(Dispatchers.IO) {
                        copyRobotImage(context.applicationContext, uri)
                    }
                    if (saved != null) {
                        prefs.robotImagePath = saved.absolutePath
                        robotImagePath = saved.absolutePath
                    }
                }
            }
        }
    }

    LaunchedEffect(openImagePicker) {
        if (openImagePicker) {
            onImagePickerConsumed()
            if (PermissionUtil.hasOverlay(context) && !blocked()) {
                imagePicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }
        }
    }
    LaunchedEffect(focusPermissions) {
        if (focusPermissions) {
            delay(150)
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshKey++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back)
                )
            }
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // --- Robot flottant ---
        SettingsCard(title = stringResource(R.string.settings_section_robot)) {
            val overlayGranted = PermissionUtil.hasOverlay(context)
            refreshKey
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (PermissionUtil.hasOverlay(context)) {
                            context.startForegroundService(
                                Intent(context, OverlayService::class.java)
                            )
                        }
                    },
                    enabled = overlayGranted
                ) {
                    Text(stringResource(R.string.settings_robot_show))
                }
                if (OverlayService.isRunning) {
                    OutlinedButton(
                        onClick = {
                            runCatching { context.stopService(Intent(context, OverlayService::class.java)) }
                            refreshKey++
                        }
                    ) {
                        Text(stringResource(R.string.overlay_menu_hide))
                    }
                }
            }
            if (!overlayGranted) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.toast_overlay_permission_needed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            RobotSizeControls(
                size = robotSize,
                sizeDp = robotSizeDp,
                onPresetSelected = {
                    robotSize = it
                    robotSizeDp = 0
                    prefs.robotSize = it
                    prefs.robotSizeDp = 0
                },
                onSizeDpChange = { applyRobotSizeDp(it) }
            )

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(
                    R.string.settings_robot_opacity_value,
                    (robotOpacity * 100).toInt()
                ),
                style = MaterialTheme.typography.titleSmall
            )
            Slider(
                value = robotOpacity,
                onValueChange = {
                    robotOpacity = it
                    prefs.robotOpacity = it
                },
                valueRange = 0.5f..1f,
                steps = 9,
                modifier = Modifier
                    .tvSliderKeys(robotOpacity, 0.5f..1f, 9) {
                        robotOpacity = it
                        prefs.robotOpacity = it
                    }
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.settings_robot_snap),
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = robotSnap,
                    onCheckedChange = {
                        robotSnap = it
                        prefs.robotSnapToEdge = it
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        if (!blocked()) {
                            imagePicker.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        }
                    }
                ) {
                    Text(stringResource(R.string.action_change_image))
                }
                if (robotImagePath != null) {
                    OutlinedButton(
                        onClick = {
                            if (!blocked()) {
                                File(context.filesDir, "robot").listFiles()?.forEach { it.delete() }
                                prefs.robotImagePath = null
                                robotImagePath = null
                            }
                        }
                    ) {
                        Text(stringResource(R.string.action_default_image))
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                stringResource(R.string.avatar_pick_title),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                stringResource(R.string.avatar_pick_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            AvatarPicker(
                selectedId = robotAvatar,
                onSelect = { id ->
                    if (!blocked()) {
                        robotAvatar = id
                        prefs.aiAvatar = id
                        // Un avatar intégré remplace l'image importée pour être visible tout de suite.
                        if (prefs.robotImagePath != null) {
                            runCatching { File(context.filesDir, "robot").listFiles()?.forEach { it.delete() } }
                            prefs.robotImagePath = null
                            robotImagePath = null
                        }
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                runCatching { ProfileStore.setAvatar(prefs, prefs.activeProfileId, id) }
                            }
                        }
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- Volume ---
        SettingsCard(title = stringResource(R.string.settings_section_volume)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.settings_volume_orhun_panel),
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = orhunVolumePanel,
                    onCheckedChange = {
                        if (!blocked()) {
                            orhunVolumePanel = it
                            prefs.orhunVolumePanelEnabled = it
                        }
                    }
                )
            }
            Text(
                stringResource(R.string.settings_volume_orhun_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (orhunVolumePanel) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.settings_volume_keys),
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = orhunVolumeKeys,
                        onCheckedChange = {
                            if (!blocked()) {
                                orhunVolumeKeys = it
                                prefs.orhunVolumePanelCaptureKeys = it
                            }
                        }
                    )
                }
                Text(
                    stringResource(R.string.settings_volume_keys_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    stringResource(R.string.settings_volume_timeout, orhunVolumeTimeout),
                    style = MaterialTheme.typography.titleSmall
                )
                val timeoutRange = VolumePanelMath.TIMEOUT_MIN_SEC.toFloat()..VolumePanelMath.TIMEOUT_MAX_SEC.toFloat()
                Slider(
                    value = orhunVolumeTimeout.toFloat(),
                    onValueChange = { raw ->
                        if (blocked()) return@Slider
                        val value = raw.roundToInt().coerceIn(
                            VolumePanelMath.TIMEOUT_MIN_SEC,
                            VolumePanelMath.TIMEOUT_MAX_SEC
                        )
                        orhunVolumeTimeout = value
                        prefs.orhunVolumePanelTimeoutSec = value
                    },
                    valueRange = timeoutRange,
                    steps = VolumePanelMath.TIMEOUT_MAX_SEC - VolumePanelMath.TIMEOUT_MIN_SEC - 1,
                    modifier = Modifier.tvSliderKeys(orhunVolumeTimeout.toFloat(), timeoutRange, 12) { raw ->
                        if (!blocked()) {
                            val value = raw.roundToInt().coerceIn(
                                VolumePanelMath.TIMEOUT_MIN_SEC,
                                VolumePanelMath.TIMEOUT_MAX_SEC
                            )
                            orhunVolumeTimeout = value
                            prefs.orhunVolumePanelTimeoutSec = value
                        }
                    }
                )
                Text(
                    stringResource(R.string.settings_volume_position),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = orhunVolumePosition == VolumePanelMath.POSITION_BOTTOM,
                        onClick = {
                            if (!blocked()) {
                                orhunVolumePosition = VolumePanelMath.POSITION_BOTTOM
                                prefs.orhunVolumePanelPosition = VolumePanelMath.POSITION_BOTTOM
                            }
                        },
                        label = { Text(stringResource(R.string.settings_volume_position_bottom)) }
                    )
                    FilterChip(
                        selected = orhunVolumePosition == VolumePanelMath.POSITION_TOP,
                        onClick = {
                            if (!blocked()) {
                                orhunVolumePosition = VolumePanelMath.POSITION_TOP
                                prefs.orhunVolumePanelPosition = VolumePanelMath.POSITION_TOP
                            }
                        },
                        label = { Text(stringResource(R.string.settings_volume_position_top)) }
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    stringResource(R.string.settings_volume_scale, orhunVolumeScale),
                    style = MaterialTheme.typography.titleSmall
                )
                val scaleRange = VolumePanelMath.SCALE_MIN.toFloat()..VolumePanelMath.SCALE_MAX.toFloat()
                Slider(
                    value = orhunVolumeScale.toFloat(),
                    onValueChange = { raw ->
                        if (blocked()) return@Slider
                        val value = ((raw / 5f).roundToInt() * 5).coerceIn(
                            VolumePanelMath.SCALE_MIN,
                            VolumePanelMath.SCALE_MAX
                        )
                        orhunVolumeScale = value
                        prefs.orhunVolumePanelScale = value
                    },
                    valueRange = scaleRange,
                    steps = 9,
                    modifier = Modifier.tvSliderKeys(orhunVolumeScale.toFloat(), scaleRange, 9) { raw ->
                        if (!blocked()) {
                            val value = ((raw / 5f).roundToInt() * 5).coerceIn(
                                VolumePanelMath.SCALE_MIN,
                                VolumePanelMath.SCALE_MAX
                            )
                            orhunVolumeScale = value
                            prefs.orhunVolumePanelScale = value
                        }
                    }
                )
                Text(
                    stringResource(R.string.settings_volume_step, orhunVolumeStep),
                    style = MaterialTheme.typography.titleSmall
                )
                val stepRange = VolumePanelMath.STEP_MIN.toFloat()..VolumePanelMath.STEP_MAX.toFloat()
                Slider(
                    value = orhunVolumeStep.toFloat(),
                    onValueChange = { raw ->
                        if (blocked()) return@Slider
                        val value = raw.roundToInt().coerceIn(
                            VolumePanelMath.STEP_MIN,
                            VolumePanelMath.STEP_MAX
                        )
                        orhunVolumeStep = value
                        prefs.orhunVolumePanelStep = value
                    },
                    valueRange = stepRange,
                    steps = VolumePanelMath.STEP_MAX - VolumePanelMath.STEP_MIN - 1,
                    modifier = Modifier.tvSliderKeys(orhunVolumeStep.toFloat(), stepRange, 1) { raw ->
                        if (!blocked()) {
                            val value = raw.roundToInt().coerceIn(
                                VolumePanelMath.STEP_MIN,
                                VolumePanelMath.STEP_MAX
                            )
                            orhunVolumeStep = value
                            prefs.orhunVolumePanelStep = value
                        }
                    }
                )
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = {
                        if (OrhunVolumePanel.canShow(context)) {
                            OrhunVolumePanel.show(context)
                        } else {
                            Toast.makeText(
                                context,
                                context.getString(R.string.settings_volume_test_no_permission),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                ) {
                    Text(stringResource(R.string.settings_volume_test))
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- Assistant ---
        SettingsCard(title = stringResource(R.string.settings_section_assistant)) {
            OutlinedTextField(
                value = aiName,
                onValueChange = {
                    if (blocked()) return@OutlinedTextField
                    val name = it.take(24)
                    aiName = name
                    prefs.aiName = name
                },
                label = { Text(stringResource(R.string.onboarding_ai_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = aiAppellations,
                onValueChange = {
                    if (blocked()) return@OutlinedTextField
                    val value = it.take(200)
                    aiAppellations = value
                    prefs.aiAppellations = value
                },
                label = { Text(stringResource(R.string.sec2_core_appellations_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                stringResource(R.string.sec2_core_temperature, aiTemperature),
                style = MaterialTheme.typography.titleSmall
            )
            Slider(
                value = aiTemperature,
                onValueChange = {
                    if (blocked()) return@Slider
                    val value = (it * 20).toInt() / 20f
                    aiTemperature = value
                    prefs.aiTemperature = value
                },
                valueRange = 0f..2f,
                steps = 19,
                modifier = Modifier
                    .tvSliderKeys(aiTemperature, 0f..2f, 19) { raw ->
                        if (!blocked()) {
                            val value = (raw * 20).toInt() / 20f
                            aiTemperature = value
                            prefs.aiTemperature = value
                        }
                    }
            )
            OutlinedTextField(
                value = aiMaxTokensText,
                onValueChange = {
                    if (blocked()) return@OutlinedTextField
                    val digits = it.filter { c -> c.isDigit() }.take(4)
                    aiMaxTokensText = digits
                    digits.toIntOrNull()?.let { v -> prefs.aiMaxTokens = v }
                },
                label = { Text(stringResource(R.string.sec2_core_max_tokens_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                stringResource(R.string.onboarding_ai_personality_label),
                style = MaterialTheme.typography.titleSmall
            )
            ChipRow {
                UserPreferences.PERSONALITIES.forEach { key ->
                    FilterChip(
                        selected = personality == key,
                        onClick = {
                            personality = key
                            prefs.aiPersonality = key
                        },
                        label = { Text(personalityLabel(key)) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                stringResource(R.string.onboarding_language_title),
                style = MaterialTheme.typography.titleSmall
            )
            LanguagePicker(
                selected = language,
                onSelect = {
                    language = it
                    prefs.uiLanguage = it
                    context.findActivity()?.recreate()
                }
            )

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                stringResource(R.string.onboarding_internet_title),
                style = MaterialTheme.typography.titleSmall
            )
            ChipRow {
                InternetChip(UserPreferences.INTERNET_OFFLINE, internetMode) {
                    if (!blocked()) {
                        internetMode = it
                        prefs.internetMode = it
                    }
                }
                InternetChip(UserPreferences.INTERNET_ON_DEMAND, internetMode) {
                    if (!blocked()) {
                        internetMode = it
                        prefs.internetMode = it
                    }
                }
                InternetChip(UserPreferences.INTERNET_ALWAYS, internetMode) {
                    if (!blocked()) {
                        internetMode = it
                        prefs.internetMode = it
                    }
                }
                InternetChip(UserPreferences.INTERNET_ASK, internetMode) {
                    if (!blocked()) {
                        internetMode = it
                        prefs.internetMode = it
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = dataLimitText,
                onValueChange = {
                    if (blocked()) return@OutlinedTextField
                    val digits = it.filter { c -> c.isDigit() }.take(6)
                    dataLimitText = digits
                    prefs.internetDataLimitMb = digits.toIntOrNull() ?: 0
                },
                label = { Text(stringResource(R.string.sec2_core_data_limit_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.sec2_core_notify_internet),
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = notifyInternet,
                    onCheckedChange = {
                        if (blocked()) return@Switch
                        notifyInternet = it
                        prefs.notifyInternet = it
                    }
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.sec2_core_notify_app),
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = notifyAppControl,
                    onCheckedChange = {
                        if (blocked()) return@Switch
                        notifyAppControl = it
                        prefs.notifyAppControl = it
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- IA en ligne : Mes comptes ---
        SettingsCard(title = stringResource(R.string.online_accounts_title)) {
            Text(
                stringResource(R.string.online_accounts_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                stringResource(R.string.online_accounts_current, accountLabel),
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(6.dp))
            Button(onClick = { showAccounts = true }, enabled = !blocked()) {
                Text(stringResource(R.string.online_accounts_manage))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- Contacts ---
        SettingsCard(title = stringResource(R.string.settings_section_contacts)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.settings_confirm_action),
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = confirmBeforeAction,
                    onCheckedChange = {
                        if (!blocked()) {
                            confirmBeforeAction = it
                            prefs.confirmBeforeAction = it
                        }
                    }
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.settings_contact_learning),
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = contactLearning,
                    onCheckedChange = {
                        if (!blocked()) {
                            contactLearning = it
                            prefs.contactLearningEnabled = it
                        }
                    }
                )
            }
            Text(
                stringResource(R.string.settings_contacts_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- Voix ---
        SettingsCard(title = stringResource(R.string.settings_section_voice)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.voice_speak_replies), modifier = Modifier.weight(1f))
                Switch(
                    checked = speakReplies,
                    onCheckedChange = {
                        speakReplies = it
                        prefs.speakReplies = it
                    }
                )
            }
            Text(
                stringResource(R.string.voice_speak_replies_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                stringResource(R.string.voice_rate, (voiceRate * 100).toInt()),
                style = MaterialTheme.typography.titleSmall
            )
            Slider(
                value = voiceRate,
                onValueChange = {
                    voiceRate = it
                    prefs.voiceRate = it
                },
                valueRange = 0.5f..2f,
                steps = 14,
                modifier = Modifier
                    .tvSliderKeys(voiceRate, 0.5f..2f, 14) {
                        voiceRate = it
                        prefs.voiceRate = it
                    }
            )
            Text(
                stringResource(R.string.voice_pitch, (voicePitch * 100).toInt()),
                style = MaterialTheme.typography.titleSmall
            )
            Slider(
                value = voicePitch,
                onValueChange = {
                    voicePitch = it
                    prefs.voicePitch = it
                },
                valueRange = 0.5f..2f,
                steps = 14,
                modifier = Modifier
                    .tvSliderKeys(voicePitch, 0.5f..2f, 14) {
                        voicePitch = it
                        prefs.voicePitch = it
                    }
            )
            Text(
                stringResource(R.string.voice_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = { showVoiceDiagnostic = true }) {
                Text(stringResource(R.string.voice_diag_title))
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- Apparence ---
        SettingsCard(title = stringResource(R.string.settings_section_appearance)) {
            ChipRow {
                ThemeChip(UserPreferences.THEME_SYSTEM, theme) { onThemeSelected(it) }
                ThemeChip(UserPreferences.THEME_LIGHT, theme) { onThemeSelected(it) }
                ThemeChip(UserPreferences.THEME_DARK, theme) { onThemeSelected(it) }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                stringResource(R.string.sec2_core_brightness, (brightness * 100).toInt()),
                style = MaterialTheme.typography.titleSmall
            )
            Slider(
                value = brightness,
                onValueChange = {
                    if (blocked()) return@Slider
                    val value = (it * 10).toInt() / 10f
                    brightness = value.coerceIn(0.3f, 1f)
                    prefs.screenBrightness = brightness
                },
                valueRange = 0.3f..1f,
                steps = 6,
                modifier = Modifier
                    .tvSliderKeys(brightness, 0.3f..1f, 6) { raw ->
                        if (!blocked()) {
                            val value = (raw * 10).toInt() / 10f
                            brightness = value.coerceIn(0.3f, 1f)
                            prefs.screenBrightness = brightness
                        }
                    }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- Permissions ---
        SettingsCard(title = stringResource(R.string.settings_section_permissions)) {
            refreshKey
            PermissionRow(
                label = stringResource(R.string.permission_overlay),
                granted = PermissionUtil.hasOverlay(context),
                onRequest = {
                    settingsLauncher.launch(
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
                onRequest = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            )
            PermissionRow(
                label = stringResource(R.string.permission_microphone),
                granted = PermissionUtil.hasPermission(context, Manifest.permission.RECORD_AUDIO),
                onRequest = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
            )
            PermissionRow(
                label = stringResource(R.string.permission_contacts),
                granted = PermissionUtil.hasPermission(context, Manifest.permission.READ_CONTACTS),
                onRequest = { permissionLauncher.launch(Manifest.permission.READ_CONTACTS) }
            )
            PermissionRow(
                label = stringResource(R.string.permission_accessibility),
                granted = PermissionUtil.isAccessibilityEnabled(context),
                onRequest = {
                    settingsLauncher.launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            )
            PermissionRow(
                label = stringResource(R.string.permission_notification_listener),
                granted = OrhunNotificationListener.isEnabled(context),
                onRequest = {
                    runCatching {
                        settingsLauncher.launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // --- Sections ajoutées (profils, incognito, réveil, polices, style, sauvegarde, légal…) ---
        SettingsExtraSections(onOpenProfiles = onOpenProfiles)

        // --- À propos ---
        SettingsCard(title = stringResource(R.string.settings_section_about)) {
            val versionName = remember {
                runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                }.getOrNull() ?: "0.1"
            }
            Text(stringResource(R.string.settings_version, versionName))
            Spacer(modifier = Modifier.height(4.dp))
            Text(stringResource(R.string.settings_developer))
            Text(stringResource(R.string.settings_contact))
            Text(stringResource(R.string.settings_license))
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                stringResource(R.string.settings_free_note),
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://github.com/davidharputoglu/Orhun_AI")
                            )
                        )
                    }
                }
            ) {
                Text(stringResource(R.string.settings_github))
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                stringResource(R.string.settings_copyright),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                stringResource(R.string.settings_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showAccounts) {
        Dialog(
            onDismissRequest = {
                showAccounts = false
                accountsVersion++
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            OnlineAccountsScreen(
                prefs = prefs,
                onClose = {
                    showAccounts = false
                    accountsVersion++
                },
                onChanged = { accountsVersion++ }
            )
        }
    }

    if (showVoiceDiagnostic) {
        Dialog(
            onDismissRequest = { showVoiceDiagnostic = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            VoiceDiagnosticScreen(onClose = { showVoiceDiagnostic = false })
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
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

const val ROBOT_SIZE_LABEL_TAG = "robot_size_label"
const val ROBOT_SIZE_SLIDER_TAG = "robot_size_slider"

fun robotSizePresetTag(value: String): String = "robot_size_preset_$value"

/** Taille du robot : préréglages et curseur de taille libre (testés par RobotSizeSettingsUiTest). */
@Composable
fun RobotSizeControls(
    size: String,
    sizeDp: Int,
    onPresetSelected: (String) -> Unit,
    onSizeDpChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentRobotDp = UserPreferences.effectiveRobotSizeDp(size, sizeDp)
    Column(modifier = modifier) {
        Text(stringResource(R.string.settings_robot_size), style = MaterialTheme.typography.titleSmall)
        ChipRow {
            listOf(
                UserPreferences.ROBOT_TINY,
                UserPreferences.ROBOT_SMALL,
                UserPreferences.ROBOT_MEDIUM,
                UserPreferences.ROBOT_LARGE
            ).forEach { preset ->
                SizeChip(
                    preset,
                    currentRobotDp == UserPreferences.presetRobotSizeDp(preset),
                    modifier = Modifier.testTag(robotSizePresetTag(preset))
                ) { onPresetSelected(it) }
            }
        }
        Spacer(Modifier.height(8.dp))
        val dpLabel = stringResource(R.string.robot_size_dp_value, currentRobotDp)
        val presetLabel = when (currentRobotDp) {
            UserPreferences.presetRobotSizeDp(UserPreferences.ROBOT_TINY) -> stringResource(R.string.robot_size_tiny)
            UserPreferences.presetRobotSizeDp(UserPreferences.ROBOT_SMALL) -> stringResource(R.string.robot_size_small)
            UserPreferences.presetRobotSizeDp(UserPreferences.ROBOT_MEDIUM) -> stringResource(R.string.robot_size_medium)
            UserPreferences.presetRobotSizeDp(UserPreferences.ROBOT_LARGE) -> stringResource(R.string.robot_size_large)
            else -> null
        }
        Text(
            text = if (presetLabel != null) {
                "$presetLabel ($dpLabel)"
            } else {
                stringResource(R.string.settings_robot_size_value, currentRobotDp)
            },
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.testTag(ROBOT_SIZE_LABEL_TAG)
        )
        val sizeRange = UserPreferences.ROBOT_MIN_DP.toFloat()..UserPreferences.ROBOT_MAX_DP.toFloat()
        Slider(
            value = currentRobotDp.toFloat(),
            onValueChange = { raw ->
                onSizeDpChange(raw.roundToInt().coerceIn(UserPreferences.ROBOT_MIN_DP, UserPreferences.ROBOT_MAX_DP))
            },
            valueRange = sizeRange,
            modifier = Modifier
                .testTag(ROBOT_SIZE_SLIDER_TAG)
                .tvSliderKeys(currentRobotDp.toFloat(), sizeRange, 0) { raw ->
                    onSizeDpChange(raw.roundToInt().coerceIn(UserPreferences.ROBOT_MIN_DP, UserPreferences.ROBOT_MAX_DP))
                }
        )
        Text(
            text = stringResource(R.string.settings_robot_size_range),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SizeChip(
    value: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onSelect: (String) -> Unit
) {
    val label = when (value) {
        UserPreferences.ROBOT_TINY -> stringResource(R.string.robot_size_tiny)
        UserPreferences.ROBOT_SMALL -> stringResource(R.string.robot_size_small)
        UserPreferences.ROBOT_LARGE -> stringResource(R.string.robot_size_large)
        else -> stringResource(R.string.robot_size_medium)
    }
    FilterChip(
        selected = selected,
        onClick = { onSelect(value) },
        label = { Text(label) },
        modifier = modifier
    )
}

@Composable
private fun ThemeChip(value: String, selected: String, onSelect: (String) -> Unit) {
    val label = when (value) {
        UserPreferences.THEME_LIGHT -> stringResource(R.string.settings_theme_light)
        UserPreferences.THEME_DARK -> stringResource(R.string.settings_theme_dark)
        else -> stringResource(R.string.settings_theme_system)
    }
    FilterChip(selected = selected == value, onClick = { onSelect(value) }, label = { Text(label) })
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
private fun PermissionRow(label: String, granted: Boolean, onRequest: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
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
