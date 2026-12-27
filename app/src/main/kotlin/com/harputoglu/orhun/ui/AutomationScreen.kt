package com.harputoglu.orhun.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentEnforcement
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.entity.CustomCommandEntity
import com.harputoglu.orhun.data.local.entity.ScenarioEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.CalendarEventInfo
import com.harputoglu.orhun.util.CalendarHelper
import com.harputoglu.orhun.util.CustomCommandEngine
import com.harputoglu.orhun.util.InstalledApps
import com.harputoglu.orhun.util.MessageSender
import com.harputoglu.orhun.util.PermissionUtil
import com.harputoglu.orhun.util.PreferredApps
import com.harputoglu.orhun.util.ScenarioEngine
import com.harputoglu.orhun.util.ScenarioExecutor
import com.harputoglu.orhun.util.ScenarioScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val conditionTypes = listOf(
    ScenarioEngine.COND_TIME,
    ScenarioEngine.COND_DAY,
    ScenarioEngine.COND_BATTERY,
    ScenarioEngine.COND_WIFI,
    ScenarioEngine.COND_INTERNET,
    ScenarioEngine.COND_NOTIFICATION,
    ScenarioEngine.COND_APP_OPEN,
    ScenarioEngine.COND_WAKE_WORD,
    ScenarioEngine.COND_LOCATION,
    ScenarioEngine.COND_CALENDAR,
    ScenarioEngine.COND_AI_NAME
)

private val actionTypes = listOf(
    ScenarioEngine.ACT_NOTIFY,
    ScenarioEngine.ACT_OPEN_APP,
    ScenarioEngine.ACT_SPEAK,
    ScenarioEngine.ACT_THEME,
    ScenarioEngine.ACT_INCOGNITO_ON,
    ScenarioEngine.ACT_INCOGNITO_OFF,
    ScenarioEngine.ACT_URL,
    ScenarioEngine.ACT_NOTE,
    ScenarioEngine.ACT_SMS,
    ScenarioEngine.ACT_CALL,
    ScenarioEngine.ACT_CLIPBOARD,
    ScenarioEngine.ACT_TRANSLATE,
    ScenarioEngine.ACT_READ_ALOUD,
    ScenarioEngine.ACT_WIFI_PANEL,
    ScenarioEngine.ACT_BLUETOOTH_PANEL,
    ScenarioEngine.ACT_AIRPLANE_PANEL,
    ScenarioEngine.ACT_INTERNET_ON,
    ScenarioEngine.ACT_INTERNET_OFF,
    ScenarioEngine.ACT_FILE,
    ScenarioEngine.ACT_CONTROL_APP,
    ScenarioEngine.ACT_AI,
    ScenarioEngine.ACT_WRITE_DOC,
    ScenarioEngine.ACT_FILL_FORM,
    ScenarioEngine.ACT_SCREENSHOT,
    ScenarioEngine.ACT_MUSIC,
    ScenarioEngine.ACT_PODCAST,
    ScenarioEngine.ACT_EMAIL,
    ScenarioEngine.ACT_EXPORT,
    ScenarioEngine.ACT_LANGUAGE
)

/** Actions qui ne demandent aucune valeur. */
private val noValueActions = setOf(
    ScenarioEngine.ACT_INCOGNITO_ON,
    ScenarioEngine.ACT_INCOGNITO_OFF,
    ScenarioEngine.ACT_WIFI_PANEL,
    ScenarioEngine.ACT_BLUETOOTH_PANEL,
    ScenarioEngine.ACT_AIRPLANE_PANEL,
    ScenarioEngine.ACT_INTERNET_ON,
    ScenarioEngine.ACT_INTERNET_OFF,
    ScenarioEngine.ACT_SCREENSHOT,
    ScenarioEngine.ACT_EXPORT
)

@Composable
private fun conditionLabel(type: String): String = stringResource(
    when (type) {
        ScenarioEngine.COND_TIME -> R.string.auto_cond_time
        ScenarioEngine.COND_WEEKLY -> R.string.auto_cond_weekly
        ScenarioEngine.COND_DAY -> R.string.auto_cond_day
        ScenarioEngine.COND_BATTERY -> R.string.auto_cond_battery
        ScenarioEngine.COND_WIFI -> R.string.auto_cond_wifi
        ScenarioEngine.COND_INTERNET -> R.string.auto_cond_internet
        ScenarioEngine.COND_NOTIFICATION -> R.string.auto_cond_notification
        ScenarioEngine.COND_APP_OPEN -> R.string.auto_cond_app_open
        ScenarioEngine.COND_WAKE_WORD -> R.string.auto_cond_wake_word
        ScenarioEngine.COND_LOCATION -> R.string.auto2_cond_location
        ScenarioEngine.COND_CALENDAR -> R.string.auto2_cond_calendar
        ScenarioEngine.COND_AI_NAME -> R.string.auto2_cond_ai_name
        else -> R.string.auto_condition
    }
)

@Composable
private fun actionLabel(type: String): String = stringResource(
    when (type) {
        ScenarioEngine.ACT_NOTIFY -> R.string.auto_act_notify
        ScenarioEngine.ACT_OPEN_APP -> R.string.auto_act_open_app
        ScenarioEngine.ACT_MESSAGE -> R.string.auto_act_message
        ScenarioEngine.ACT_SPEAK -> R.string.auto_act_speak
        ScenarioEngine.ACT_THEME -> R.string.auto_act_theme
        ScenarioEngine.ACT_INCOGNITO_ON -> R.string.auto_act_incognito_on
        ScenarioEngine.ACT_INCOGNITO_OFF -> R.string.auto_act_incognito_off
        ScenarioEngine.ACT_URL -> R.string.auto_act_url
        ScenarioEngine.ACT_NOTE -> R.string.auto_act_note
        ScenarioEngine.ACT_SMS -> R.string.auto2_act_sms
        ScenarioEngine.ACT_CALL -> R.string.auto2_act_call
        ScenarioEngine.ACT_CLIPBOARD -> R.string.auto2_act_clipboard
        ScenarioEngine.ACT_TRANSLATE -> R.string.auto2_act_translate
        ScenarioEngine.ACT_READ_ALOUD -> R.string.auto2_act_read_aloud
        ScenarioEngine.ACT_WIFI_PANEL -> R.string.auto2_act_wifi
        ScenarioEngine.ACT_BLUETOOTH_PANEL -> R.string.auto2_act_bluetooth
        ScenarioEngine.ACT_AIRPLANE_PANEL -> R.string.auto2_act_airplane
        ScenarioEngine.ACT_INTERNET_ON -> R.string.auto2_act_internet_on
        ScenarioEngine.ACT_INTERNET_OFF -> R.string.auto2_act_internet_off
        ScenarioEngine.ACT_FILE -> R.string.auto_extra_act_file
        ScenarioEngine.ACT_CONTROL_APP -> R.string.auto_extra_act_control_app
        ScenarioEngine.ACT_AI -> R.string.auto_extra_act_ai
        ScenarioEngine.ACT_WRITE_DOC -> R.string.auto_extra_act_write_doc
        ScenarioEngine.ACT_FILL_FORM -> R.string.auto_extra_act_fill_form
        ScenarioEngine.ACT_SCREENSHOT -> R.string.auto_extra_act_screenshot
        ScenarioEngine.ACT_MUSIC -> R.string.auto_extra_act_music
        ScenarioEngine.ACT_PODCAST -> R.string.auto_extra_act_podcast
        ScenarioEngine.ACT_EMAIL -> R.string.auto_extra_act_email
        ScenarioEngine.ACT_EXPORT -> R.string.auto_extra_act_export
        ScenarioEngine.ACT_LANGUAGE -> R.string.auto_extra_act_language
        else -> R.string.auto_action
    }
)

@Composable
private fun conditionHint(type: String): String = stringResource(
    when (type) {
        ScenarioEngine.COND_TIME -> R.string.auto_cond_hint_time
        ScenarioEngine.COND_WEEKLY -> R.string.auto_cond_hint_weekly
        ScenarioEngine.COND_DAY -> R.string.auto_cond_hint_day
        ScenarioEngine.COND_BATTERY -> R.string.auto_cond_hint_battery
        ScenarioEngine.COND_WIFI -> R.string.auto_cond_hint_wifi
        ScenarioEngine.COND_INTERNET -> R.string.auto_cond_hint_internet
        ScenarioEngine.COND_NOTIFICATION -> R.string.auto_cond_hint_notification
        ScenarioEngine.COND_APP_OPEN -> R.string.auto_cond_hint_app_open
        ScenarioEngine.COND_WAKE_WORD -> R.string.auto_cond_hint_wake_word
        ScenarioEngine.COND_LOCATION -> R.string.auto2_cond_hint_location
        ScenarioEngine.COND_CALENDAR -> R.string.auto2_cond_hint_calendar
        ScenarioEngine.COND_AI_NAME -> R.string.auto2_cond_hint_ai_name
        else -> R.string.auto_condition
    }
)

@Composable
private fun actionHint(type: String): String = stringResource(
    when (type) {
        ScenarioEngine.ACT_NOTIFY -> R.string.auto_act_hint_notify
        ScenarioEngine.ACT_OPEN_APP -> R.string.auto_act_hint_open_app
        ScenarioEngine.ACT_MESSAGE -> R.string.auto_act_hint_message
        ScenarioEngine.ACT_SPEAK -> R.string.auto_act_hint_speak
        ScenarioEngine.ACT_THEME -> R.string.auto_act_hint_theme
        ScenarioEngine.ACT_URL -> R.string.auto_act_hint_url
        ScenarioEngine.ACT_NOTE -> R.string.auto_act_hint_note
        ScenarioEngine.ACT_SMS -> R.string.auto2_act_hint_sms
        ScenarioEngine.ACT_CALL -> R.string.auto2_act_hint_call
        ScenarioEngine.ACT_CLIPBOARD -> R.string.auto2_act_hint_clipboard
        ScenarioEngine.ACT_TRANSLATE -> R.string.auto2_act_hint_translate
        ScenarioEngine.ACT_READ_ALOUD -> R.string.auto2_act_hint_read_aloud
        ScenarioEngine.ACT_WIFI_PANEL,
        ScenarioEngine.ACT_BLUETOOTH_PANEL,
        ScenarioEngine.ACT_AIRPLANE_PANEL,
        ScenarioEngine.ACT_INTERNET_ON,
        ScenarioEngine.ACT_INTERNET_OFF -> R.string.auto2_act_hint_panel
        ScenarioEngine.ACT_INCOGNITO_ON, ScenarioEngine.ACT_INCOGNITO_OFF -> R.string.auto_act_hint_none
        ScenarioEngine.ACT_FILE -> R.string.auto_extra_act_hint_file
        ScenarioEngine.ACT_CONTROL_APP -> R.string.auto_extra_act_hint_control_app
        ScenarioEngine.ACT_AI -> R.string.auto_extra_act_hint_ai
        ScenarioEngine.ACT_WRITE_DOC -> R.string.auto_extra_act_hint_write_doc
        ScenarioEngine.ACT_FILL_FORM -> R.string.auto_extra_act_hint_fill_form
        ScenarioEngine.ACT_SCREENSHOT -> R.string.auto_extra_act_hint_screenshot
        ScenarioEngine.ACT_MUSIC -> R.string.auto_extra_act_hint_music
        ScenarioEngine.ACT_PODCAST -> R.string.auto_extra_act_hint_podcast
        ScenarioEngine.ACT_EMAIL -> R.string.auto_extra_act_hint_email
        ScenarioEngine.ACT_EXPORT -> R.string.auto_extra_act_hint_export
        ScenarioEngine.ACT_LANGUAGE -> R.string.auto_extra_act_hint_language
        else -> R.string.auto_action
    }
)

/** Phrases et actions proposées comme raccourcis de création, localisées par les packs. */
@Composable
private fun suggestionChips(): List<Pair<String, String>> = listOf(
    stringResource(R.string.auto2_suggest_note) to "note:%s",
    stringResource(R.string.auto2_suggest_read) to "speak:%s",
    stringResource(R.string.auto2_suggest_copy) to "clipboard:%s",
    stringResource(R.string.auto2_suggest_open) to "open_app:%s",
    stringResource(R.string.auto2_suggest_translate) to "translate:%s",
    stringResource(R.string.auto2_suggest_call) to "call:%s",
    stringResource(R.string.auto2_suggest_sms) to "sms:%s"
)

@Composable
private fun ScenarioRow(
    scenario: ScenarioEntity,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = scenario.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = ScenarioEngine.describe(
                        scenario.conditionType,
                        scenario.conditionValue,
                        scenario.actionType,
                        scenario.actionValue
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = scenario.enabled, onCheckedChange = onToggle)
            TextButton(onClick = onDelete) { Text(stringResource(R.string.auto_delete)) }
        }
    }
}

@Composable
private fun CommandRow(
    command: CustomCommandEntity,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = command.phrase,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = command.action,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (command.category.isNotBlank()) {
                    Text(
                        text = command.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Switch(checked = command.enabled, onCheckedChange = onToggle)
            TextButton(onClick = onDelete) { Text(stringResource(R.string.auto_delete)) }
        }
    }
}

private fun clipboard(context: Context): ClipboardManager? =
    context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

/** Lit une date « AAAA-MM-JJ » et une heure « HH:MM » (ou « 8h30 ») en millisecondes. */
private fun parseDateTimeMillis(date: String, time: String): Long? {
    val dm = Regex("^(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})$").find(date.trim()) ?: return null
    val tm = Regex("^(\\d{1,2})(?:[:h.](\\d{2}))?$").find(time.trim()) ?: return null
    val year = dm.groupValues[1].toIntOrNull() ?: return null
    val month = dm.groupValues[2].toIntOrNull() ?: return null
    val day = dm.groupValues[3].toIntOrNull() ?: return null
    val hour = tm.groupValues[1].toIntOrNull() ?: return null
    val minute = tm.groupValues[2].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
    if (month !in 1..12 || day !in 1..31 || hour !in 0..23 || minute !in 0..59) return null
    return runCatching {
        val cal = Calendar.getInstance().apply {
            isLenient = false
            clear()
            set(year, month - 1, day, hour, minute, 0)
        }
        cal.timeInMillis
    }.getOrNull()
}

private fun formatDateMillis(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))

private fun formatTimeMillis(millis: Long): String =
    SimpleDateFormat("HH:mm", Locale.US).format(Date(millis))

@Composable
private fun EditEventDialog(
    event: CalendarEventInfo,
    onDismiss: () -> Unit,
    onSave: (title: String, begin: Long, end: Long) -> Unit
) {
    val context = LocalContext.current
    var title by remember(event.id) { mutableStateOf(event.title) }
    var date by remember(event.id) { mutableStateOf(formatDateMillis(event.startMillis)) }
    var start by remember(event.id) { mutableStateOf(formatTimeMillis(event.startMillis)) }
    var end by remember(event.id) { mutableStateOf(formatTimeMillis(event.endMillis)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.auto2_agenda_edit_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.auto2_agenda_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text(stringResource(R.string.auto2_agenda_date)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = start,
                    onValueChange = { start = it },
                    label = { Text(stringResource(R.string.auto2_agenda_start)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = end,
                    onValueChange = { end = it },
                    label = { Text(stringResource(R.string.auto2_agenda_end)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val begin = parseDateTimeMillis(date, start)
                val finish = parseDateTimeMillis(date, end)
                if (title.isBlank() || begin == null || finish == null || finish <= begin) {
                    Toast.makeText(context, R.string.auto2_agenda_invalid, Toast.LENGTH_SHORT).show()
                } else {
                    onSave(title.trim(), begin, finish)
                }
            }) {
                Text(stringResource(R.string.auto2_agenda_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.auto2_agenda_cancel)) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SimpleDropdown(
    label: String,
    selected: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = selected,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor()
                .fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        onSelect(value)
                        expanded = false
                    }
                )
            }
        }
    }
}

/**
 * Écran Automatisations : scénarios « si condition alors action », agenda du jour
 * (lire, modifier, supprimer) et commandes personnalisées « quand je dis … alors faire … ».
 * Les scénarios et commandes sont filtrés par profil actif.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AutomationScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { OrhunApp.database }
    val prefs = remember { UserPreferences(context) }

    var profileId by remember { mutableLongStateOf(prefs.activeProfileId) }
    val scenariosFlow = remember(profileId) {
        if (profileId > 0) dao.scenarioDao().observeAllForProfile(profileId)
        else dao.scenarioDao().observeAll()
    }
    val commandsFlow = remember(profileId) {
        if (profileId > 0) dao.customCommandDao().observeAllForProfile(profileId)
        else dao.customCommandDao().observeAll()
    }
    val scenarios by scenariosFlow.collectAsState(initial = emptyList<ScenarioEntity>())
    val commands by commandsFlow.collectAsState(initial = emptyList<CustomCommandEntity>())

    var name by remember { mutableStateOf("") }
    var condType by remember { mutableStateOf(ScenarioEngine.COND_TIME) }
    var condValue by remember { mutableStateOf("") }
    var actType by remember { mutableStateOf(ScenarioEngine.ACT_NOTIFY) }
    var actValue by remember { mutableStateOf("") }

    // ----- Automatisation simple -----
    var simpleDays by remember { mutableStateOf((1..7).toSet()) }
    var simpleTimes by remember { mutableStateOf(setOf("07:00")) }
    var simpleCustomTime by remember { mutableStateOf("") }
    var simpleAction by remember { mutableStateOf(ScenarioEngine.ACT_MESSAGE) }
    val messageApps = remember {
        PreferredApps.MESSAGE_APPS.filter { it == PreferredApps.SMS || MessageSender.isInstalled(context, it) }
    }
    var simpleMessageApp by remember {
        mutableStateOf(
            if (MessageSender.isInstalled(context, PreferredApps.WHATSAPP)) PreferredApps.WHATSAPP
            else messageApps.firstOrNull() ?: PreferredApps.SMS
        )
    }
    var simpleTarget by remember { mutableStateOf("") }
    var simpleMessageText by remember { mutableStateOf("") }
    var simpleNotifyText by remember { mutableStateOf("") }
    var installedApps by remember { mutableStateOf<List<InstalledApps.App>>(emptyList()) }
    var appsLoaded by remember { mutableStateOf(false) }
    var simpleAppPackage by remember { mutableStateOf("") }
    var showAdvanced by remember { mutableStateOf(false) }

    var phrase by remember { mutableStateOf("") }
    var action by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("") }

    // ----- Agenda du jour -----
    var events by remember { mutableStateOf<List<CalendarEventInfo>>(emptyList()) }
    var canReadCalendar by remember { mutableStateOf(CalendarHelper.canRead(context)) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var editingEvent by remember { mutableStateOf<CalendarEventInfo?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        canReadCalendar = CalendarHelper.canRead(context)
        refreshTick++
    }
    var notificationsOk by remember { mutableStateOf(PermissionUtil.notificationsGranted(context)) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notificationsOk = granted }

    LaunchedEffect(Unit) {
        profileId = prefs.activeProfileId
        if (!prefs.incognito) ScenarioScheduler.reschedule(context)
    }
    LaunchedEffect(Unit) {
        installedApps = withContext(Dispatchers.IO) { InstalledApps.launchable(context) }
        appsLoaded = true
    }
    LaunchedEffect(refreshTick, canReadCalendar) {
        events = if (canReadCalendar) {
            withContext(Dispatchers.IO) {
                runCatching { CalendarHelper.todayEventsDetailed(context) }.getOrDefault(emptyList())
            }
        } else {
            emptyList()
        }
    }

    val onAddScenario: () -> Unit = {
        if (com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) {
            // Message affiché par le garde d'écriture.
        } else if (name.isBlank() || (actValue.isBlank() && actType !in noValueActions)) {
            Toast.makeText(context, R.string.auto_required, Toast.LENGTH_SHORT).show()
        } else {
            val entity = ScenarioEntity(
                name = name.trim(),
                conditionType = condType,
                conditionValue = condValue.trim(),
                actionType = actType,
                actionValue = actValue.trim(),
                profileId = prefs.activeProfileId
            )
            scope.launch {
                withContext(Dispatchers.IO) { dao.scenarioDao().insert(entity) }
                name = ""
                condValue = ""
                actValue = ""
                Toast.makeText(context, R.string.auto_added, Toast.LENGTH_SHORT).show()
                ScenarioScheduler.reschedule(context)
            }
        }
    }

    val onAddSimple: () -> Unit = {
        if (com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) {
            // Message affiché par la garde d'écriture.
        } else {
            val times = simpleTimes.sorted()
            val error = when {
                simpleDays.isEmpty() -> R.string.auto_simple_required_days
                times.isEmpty() -> R.string.auto_simple_required_time
                simpleAction == ScenarioEngine.ACT_MESSAGE && simpleTarget.isBlank() -> R.string.auto_simple_required_target
                simpleAction == ScenarioEngine.ACT_MESSAGE && simpleMessageText.isBlank() -> R.string.auto_simple_required_message
                simpleAction == ScenarioEngine.ACT_OPEN_APP && simpleAppPackage.isBlank() -> R.string.auto_simple_required_app
                simpleAction == ScenarioEngine.ACT_NOTIFY && simpleNotifyText.isBlank() -> R.string.auto_simple_required_notify
                else -> 0
            }
            if (error != 0) {
                Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
            } else {
                val targetText = simpleTarget.trim()
                val messageText = simpleMessageText.trim()
                if (simpleAction != ScenarioEngine.ACT_OPEN_APP && !notificationsOk &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                val actionValue = when (simpleAction) {
                    ScenarioEngine.ACT_MESSAGE -> "${simpleMessageApp}|$targetText|$messageText"
                    ScenarioEngine.ACT_OPEN_APP -> simpleAppPackage
                    else -> simpleNotifyText.trim()
                }
                val appLabel = if (simpleAction == ScenarioEngine.ACT_OPEN_APP) {
                    installedApps.firstOrNull { it.packageName == simpleAppPackage }?.label.orEmpty()
                } else {
                    PreferredApps.label(simpleMessageApp)
                }
                val timeText = times.joinToString(", ")
                val autoName = when (simpleAction) {
                    ScenarioEngine.ACT_NOTIFY -> context.getString(R.string.auto_simple_notification_name) + " " + timeText
                    else -> (appLabel + " " + timeText).trim()
                }
                val entity = ScenarioEntity(
                    name = autoName,
                    conditionType = ScenarioEngine.COND_WEEKLY,
                    conditionValue = ScenarioEngine.formatWeekly(simpleDays, times),
                    actionType = simpleAction,
                    actionValue = actionValue,
                    profileId = prefs.activeProfileId
                )
                scope.launch {
                    if (simpleAction == ScenarioEngine.ACT_MESSAGE) {
                        val recipient = withContext(Dispatchers.IO) {
                            ScenarioExecutor.resolveMessageRecipient(context, targetText)
                        }
                        if (recipient == null) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.sched_msg_contact_missing, targetText),
                                Toast.LENGTH_LONG
                            ).show()
                            return@launch
                        }
                        if (PreferredApps.conversationUri(simpleMessageApp, recipient.second, messageText) == null) {
                            Toast.makeText(context, R.string.auto_simple_target_unsupported, Toast.LENGTH_LONG).show()
                            return@launch
                        }
                    }
                    withContext(Dispatchers.IO) { dao.scenarioDao().insert(entity) }
                    simpleTarget = ""
                    simpleMessageText = ""
                    simpleNotifyText = ""
                    Toast.makeText(context, R.string.auto_simple_added, Toast.LENGTH_SHORT).show()
                    ScenarioScheduler.reschedule(context)
                }
            }
        }
    }

    val onAddCommand: () -> Unit = {
        if (com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) {
            // Message affiché par le garde d'écriture.
        } else if (phrase.isBlank() || action.isBlank()) {
            Toast.makeText(context, R.string.cmdperso_required, Toast.LENGTH_SHORT).show()
        } else {
            val entity = CustomCommandEntity(
                phrase = phrase.trim(),
                action = action.trim(),
                category = category.trim().ifBlank { "general" },
                profileId = prefs.activeProfileId
            )
            scope.launch {
                withContext(Dispatchers.IO) { dao.customCommandDao().insert(entity) }
                phrase = ""
                action = ""
                category = ""
                Toast.makeText(context, R.string.cmdperso_added, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val onExportCommands: () -> Unit = {
        val text = CustomCommandEngine.exportCommands(commands.map { it.phrase to it.action })
        clipboard(context)?.setPrimaryClip(ClipData.newPlainText("orhun_commands", text))
        Toast.makeText(context, R.string.cmdperso_exported, Toast.LENGTH_SHORT).show()
    }

    val onImportCommands: () -> Unit = {
        val cm = clipboard(context)
        val raw = if (cm?.primaryClip != null && cm.primaryClip!!.itemCount > 0) {
            cm.primaryClip!!.getItemAt(0)?.coerceToText(context)?.toString() ?: ""
        } else {
            ""
        }
        val parsed = CustomCommandEngine.parseImport(raw)
        if (parsed.isEmpty()) {
            Toast.makeText(context, R.string.cmdperso_import_empty, Toast.LENGTH_SHORT).show()
        } else {
            scope.launch {
                if (com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) return@launch
                withContext(Dispatchers.IO) {
                    parsed.forEach { (p, a) ->
                        dao.customCommandDao().insert(
                            CustomCommandEntity(phrase = p, action = a, profileId = prefs.activeProfileId)
                        )
                    }
                }
                Toast.makeText(
                    context,
                    context.getString(R.string.cmdperso_imported, parsed.size),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val deleteEvent: (CalendarEventInfo) -> Unit = { event ->
        if (com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) {
            // Message affiché par le garde d'écriture.
        } else if (!CalendarHelper.canWrite(context)) {
            Toast.makeText(context, R.string.auto2_agenda_permission, Toast.LENGTH_SHORT).show()
            permissionLauncher.launch(
                arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
            )
        } else {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching { CalendarHelper.deleteEvent(context, event.id) }.getOrDefault(false)
                }
                Toast.makeText(
                    context,
                    if (ok) R.string.auto2_agenda_deleted else R.string.auto2_agenda_failed,
                    Toast.LENGTH_SHORT
                ).show()
                refreshTick++
            }
        }
    }

    val categories = remember(commands) {
        commands.map { it.category.ifBlank { "general" } }.distinct()
    }
    val visibleCommands = if (selectedCategory.isEmpty()) {
        commands
    } else {
        commands.filter { it.category.ifBlank { "general" } == selectedCategory }
    }
    val suggestions = suggestionChips()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp)
    ) {
        Text(
            text = stringResource(R.string.auto_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))

        // ----- Scénarios -----
        Text(
            text = stringResource(R.string.auto_section_scenarios),
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(4.dp))
        if (scenarios.isEmpty()) {
            Text(
                text = stringResource(R.string.auto_empty_scenarios),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        scenarios.forEach { scenario ->
            ScenarioRow(
                scenario = scenario,
                onToggle = { enabled ->
                    scope.launch {
                        if (com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) return@launch
                        withContext(Dispatchers.IO) {
                            dao.scenarioDao().update(scenario.copy(enabled = enabled))
                        }
                        ScenarioScheduler.reschedule(context)
                    }
                },
                onDelete = {
                    scope.launch {
                        if (com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) return@launch
                        withContext(Dispatchers.IO) {
                            dao.scenarioDao().delete(scenario)
                            ScenarioScheduler.cancel(context, scenario.id)
                        }
                        ScenarioScheduler.reschedule(context)
                    }
                }
            )
        }
        OutlinedButton(
            onClick = {
                if (com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) return@OutlinedButton
                ScenarioScheduler.reschedule(context)
                Toast.makeText(context, R.string.auto_rescheduled, Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.auto_reschedule)) }
        Spacer(Modifier.height(8.dp))

        // ----- Automatisation simple : jours, heures, puis message / application / notification -----
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text(
                    text = stringResource(R.string.auto_simple_title),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.auto_simple_days),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    val shortcuts = listOf(
                        (1..7).toSet() to R.string.auto_simple_days_all,
                        (1..5).toSet() to R.string.auto_simple_days_weekdays,
                        setOf(6, 7) to R.string.auto_simple_days_weekend
                    )
                    shortcuts.forEach { (days, res) ->
                        FilterChip(
                            selected = simpleDays == days,
                            onClick = { simpleDays = days },
                            label = { Text(stringResource(res)) },
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                }
                // Pas de taille tactile minimale imposée : 7 jours tiennent sur une ligne
                // en taille normale ; en écran étroit ou grande police, FlowRow passe à la ligne.
                CompositionLocalProvider(LocalMinimumInteractiveComponentEnforcement provides false) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val dayKeys = listOf(
                            R.string.auto_simple_day_mon, R.string.auto_simple_day_tue,
                            R.string.auto_simple_day_wed, R.string.auto_simple_day_thu,
                            R.string.auto_simple_day_fri, R.string.auto_simple_day_sat,
                            R.string.auto_simple_day_sun
                        )
                        dayKeys.forEachIndexed { index, res ->
                            val day = index + 1
                            val selected = day in simpleDays
                            Surface(
                                selected = selected,
                                onClick = {
                                    simpleDays = if (selected) simpleDays - day else simpleDays + day
                                },
                                shape = FilterChipDefaults.shape,
                                color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                                contentColor = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .widthIn(min = 42.dp)
                                    .heightIn(min = 44.dp)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(res),
                                        textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.auto_simple_days_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.auto_simple_times),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val presetTimes = remember { listOf("07:00", "08:00", "09:00", "12:00", "18:00", "20:00") }
                val shownTimes = remember(simpleTimes) {
                    (presetTimes + simpleTimes.filter { it !in presetTimes }).sorted()
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    shownTimes.forEach { time ->
                        FilterChip(
                            selected = time in simpleTimes,
                            onClick = {
                                simpleTimes = if (time in simpleTimes) simpleTimes - time else simpleTimes + time
                            },
                            label = { Text(time) },
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = simpleCustomTime,
                        onValueChange = { simpleCustomTime = it },
                        label = { Text(stringResource(R.string.auto_simple_time_custom)) },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    TextButton(onClick = {
                        val parsed = ScenarioEngine.parseTime(simpleCustomTime)
                        if (parsed == null) {
                            Toast.makeText(context, R.string.auto_simple_time_invalid, Toast.LENGTH_SHORT).show()
                        } else {
                            val formatted = String.format(Locale.ROOT, "%02d:%02d", parsed.first, parsed.second)
                            simpleTimes = simpleTimes + formatted
                            simpleCustomTime = ""
                        }
                    }) { Text(stringResource(R.string.auto_simple_time_add)) }
                }
                Spacer(Modifier.height(6.dp))
                val actionOptions = remember {
                    listOf(
                        ScenarioEngine.ACT_MESSAGE to R.string.auto_simple_act_message,
                        ScenarioEngine.ACT_OPEN_APP to R.string.auto_simple_act_open_app,
                        ScenarioEngine.ACT_NOTIFY to R.string.auto_simple_act_notify
                    )
                }
                SimpleDropdown(
                    label = stringResource(R.string.auto_simple_action),
                    selected = stringResource(
                        actionOptions.firstOrNull { it.first == simpleAction }?.second ?: R.string.auto_simple_act_message
                    ),
                    options = actionOptions.map { it.first to stringResource(it.second) },
                    onSelect = { simpleAction = it }
                )
                Spacer(Modifier.height(6.dp))
                when (simpleAction) {
                    ScenarioEngine.ACT_MESSAGE -> {
                        SimpleDropdown(
                            label = stringResource(R.string.auto_simple_message_app),
                            selected = PreferredApps.label(simpleMessageApp),
                            options = messageApps.map { it to PreferredApps.label(it) },
                            onSelect = { simpleMessageApp = it }
                        )
                        Spacer(Modifier.height(4.dp))
                        OutlinedTextField(
                            value = simpleTarget,
                            onValueChange = { simpleTarget = it },
                            label = { Text(stringResource(R.string.auto_simple_message_to)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Spacer(Modifier.height(4.dp))
                        OutlinedTextField(
                            value = simpleMessageText,
                            onValueChange = { simpleMessageText = it },
                            label = { Text(stringResource(R.string.auto_simple_message_text)) },
                            placeholder = { Text(stringResource(R.string.auto_simple_message_hint)) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.auto_simple_message_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ScenarioEngine.ACT_OPEN_APP -> {
                        if (!appsLoaded) {
                            Text(
                                text = stringResource(R.string.auto_simple_app_loading),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (installedApps.isEmpty()) {
                            Text(
                                text = stringResource(R.string.auto_simple_app_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            SimpleDropdown(
                                label = stringResource(R.string.auto_simple_app),
                                selected = installedApps.firstOrNull { it.packageName == simpleAppPackage }?.label.orEmpty(),
                                options = installedApps.map { it.packageName to it.label },
                                onSelect = { simpleAppPackage = it }
                            )
                        }
                    }
                    else -> {
                        OutlinedTextField(
                            value = simpleNotifyText,
                            onValueChange = { simpleNotifyText = it },
                            label = { Text(stringResource(R.string.auto_simple_notify_text)) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                if (simpleAction != ScenarioEngine.ACT_OPEN_APP && !notificationsOk) {
                    Text(
                        text = stringResource(R.string.auto_simple_notifications_off),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }) { Text(stringResource(R.string.auto_simple_notifications_allow)) }
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = onAddSimple, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.auto_simple_add))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        TextButton(onClick = { showAdvanced = !showAdvanced }) {
            Text(stringResource(R.string.auto_advanced_toggle))
        }
        if (showAdvanced) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = stringResource(R.string.auto_new_scenario),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.auto_name)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.auto_condition),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        conditionTypes.forEach { type ->
                            FilterChip(
                                selected = condType == type,
                                onClick = { condType = type },
                                label = { Text(conditionLabel(type)) },
                                modifier = Modifier.padding(end = 6.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = condValue,
                        onValueChange = { condValue = it },
                        label = { Text(conditionHint(condType)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = condType != ScenarioEngine.COND_LOCATION
                    )
                    if (condType == ScenarioEngine.COND_LOCATION) {
                        Text(
                            text = stringResource(R.string.auto2_location_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.auto_action),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        actionTypes.forEach { type ->
                            FilterChip(
                                selected = actType == type,
                                onClick = { actType = type },
                                label = { Text(actionLabel(type)) },
                                modifier = Modifier.padding(end = 6.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = actValue,
                        onValueChange = { actValue = it },
                        label = { Text(actionHint(actType)) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = actType !in noValueActions
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(onClick = onAddScenario, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.auto_add))
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // ----- Agenda du jour -----
        Text(
            text = stringResource(R.string.auto2_agenda_section),
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(4.dp))
        if (!canReadCalendar) {
            Text(
                text = stringResource(R.string.auto2_agenda_permission),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = {
                    permissionLauncher.launch(
                        arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.auto2_agenda_allow)) }
        } else {
            if (events.isEmpty()) {
                Text(
                    text = stringResource(R.string.auto2_agenda_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            events.forEach { event ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = event.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = event.timeLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { editingEvent = event }) {
                            Text(stringResource(R.string.auto2_agenda_edit))
                        }
                        TextButton(onClick = { deleteEvent(event) }) {
                            Text(stringResource(R.string.auto_delete))
                        }
                    }
                }
            }
            Text(
                text = stringResource(R.string.auto2_agenda_saved_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            OutlinedButton(
                onClick = { refreshTick++ },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.auto2_agenda_refresh)) }
        }

        Spacer(Modifier.height(16.dp))

        // ----- Commandes personnalisées -----
        Text(
            text = stringResource(R.string.auto_section_commands),
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.cmdperso_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(R.string.auto2_cmdperso_help_extra),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(R.string.auto_extra_cmd_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))
        if (categories.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                FilterChip(
                    selected = selectedCategory.isEmpty(),
                    onClick = { selectedCategory = "" },
                    label = { Text(stringResource(R.string.auto2_category_all)) },
                    modifier = Modifier.padding(end = 6.dp)
                )
                categories.forEach { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat) },
                        modifier = Modifier.padding(end = 6.dp)
                    )
                }
            }
        }
        if (visibleCommands.isEmpty()) {
            Text(
                text = stringResource(R.string.auto_empty_commands),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        visibleCommands.forEach { command ->
            CommandRow(
                command = command,
                onToggle = { enabled ->
                    scope.launch {
                        if (com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) return@launch
                        withContext(Dispatchers.IO) {
                            dao.customCommandDao().update(command.copy(enabled = enabled))
                        }
                    }
                },
                onDelete = {
                    scope.launch {
                        if (com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) return@launch
                        withContext(Dispatchers.IO) { dao.customCommandDao().delete(command) }
                    }
                }
            )
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = onExportCommands,
                modifier = Modifier.weight(1f).padding(end = 4.dp)
            ) { Text(stringResource(R.string.cmdperso_export)) }
            OutlinedButton(
                onClick = onImportCommands,
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            ) { Text(stringResource(R.string.cmdperso_import)) }
        }
        Spacer(Modifier.height(8.dp))

        // ----- Suggestions -----
        Text(
            text = stringResource(R.string.auto2_suggestions_title),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            suggestions.forEach { (suggestionPhrase, suggestionAction) ->
                FilterChip(
                    selected = phrase == suggestionPhrase && action == suggestionAction,
                    onClick = {
                        phrase = suggestionPhrase
                        action = suggestionAction
                    },
                    label = { Text(suggestionPhrase) },
                    modifier = Modifier.padding(end = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(10.dp)) {
                OutlinedTextField(
                    value = phrase,
                    onValueChange = { phrase = it },
                    label = { Text(stringResource(R.string.cmdperso_phrase)) },
                    placeholder = { Text(stringResource(R.string.cmdperso_hint_phrase)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = action,
                    onValueChange = { action = it },
                    label = { Text(stringResource(R.string.cmdperso_action)) },
                    placeholder = { Text(stringResource(R.string.cmdperso_hint_action)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text(stringResource(R.string.cmdperso_category)) },
                    placeholder = { Text(stringResource(R.string.cmdperso_hint_category)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(6.dp))
                Button(onClick = onAddCommand, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.cmdperso_add))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    editingEvent?.let { event ->
        EditEventDialog(
            event = event,
            onDismiss = { editingEvent = null },
            onSave = { title, begin, end ->
                editingEvent = null
                if (com.harputoglu.orhun.util.IncognitoWriteGate.blocks(context, prefs)) {
                    // Message affiché par le garde d'écriture.
                } else if (!CalendarHelper.canWrite(context)) {
                    Toast.makeText(context, R.string.auto2_agenda_failed, Toast.LENGTH_SHORT).show()
                    permissionLauncher.launch(
                        arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
                    )
                } else {
                    scope.launch {
                        val ok = withContext(Dispatchers.IO) {
                            runCatching {
                                CalendarHelper.updateEvent(context, event.id, title, begin, end)
                            }.getOrDefault(false)
                        }
                        Toast.makeText(
                            context,
                            if (ok) R.string.auto2_agenda_updated else R.string.auto2_agenda_failed,
                            Toast.LENGTH_SHORT
                        ).show()
                        refreshTick++
                    }
                }
            }
        )
    }
}
