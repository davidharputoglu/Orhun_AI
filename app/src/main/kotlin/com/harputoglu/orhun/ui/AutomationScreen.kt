package com.harputoglu.orhun.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.entity.CustomCommandEntity
import com.harputoglu.orhun.data.local.entity.ScenarioEntity
import com.harputoglu.orhun.util.CustomCommandEngine
import com.harputoglu.orhun.util.ScenarioEngine
import com.harputoglu.orhun.util.ScenarioScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val conditionTypes = listOf(
    ScenarioEngine.COND_TIME,
    ScenarioEngine.COND_DAY,
    ScenarioEngine.COND_BATTERY,
    ScenarioEngine.COND_WIFI,
    ScenarioEngine.COND_INTERNET,
    ScenarioEngine.COND_NOTIFICATION,
    ScenarioEngine.COND_APP_OPEN,
    ScenarioEngine.COND_WAKE_WORD
)

private val actionTypes = listOf(
    ScenarioEngine.ACT_NOTIFY,
    ScenarioEngine.ACT_OPEN_APP,
    ScenarioEngine.ACT_SPEAK,
    ScenarioEngine.ACT_THEME,
    ScenarioEngine.ACT_INCOGNITO_ON,
    ScenarioEngine.ACT_INCOGNITO_OFF,
    ScenarioEngine.ACT_URL,
    ScenarioEngine.ACT_NOTE
)

@Composable
private fun conditionLabel(type: String): String = stringResource(
    when (type) {
        ScenarioEngine.COND_TIME -> R.string.auto_cond_time
        ScenarioEngine.COND_DAY -> R.string.auto_cond_day
        ScenarioEngine.COND_BATTERY -> R.string.auto_cond_battery
        ScenarioEngine.COND_WIFI -> R.string.auto_cond_wifi
        ScenarioEngine.COND_INTERNET -> R.string.auto_cond_internet
        ScenarioEngine.COND_NOTIFICATION -> R.string.auto_cond_notification
        ScenarioEngine.COND_APP_OPEN -> R.string.auto_cond_app_open
        ScenarioEngine.COND_WAKE_WORD -> R.string.auto_cond_wake_word
        else -> R.string.auto_condition
    }
)

@Composable
private fun actionLabel(type: String): String = stringResource(
    when (type) {
        ScenarioEngine.ACT_NOTIFY -> R.string.auto_act_notify
        ScenarioEngine.ACT_OPEN_APP -> R.string.auto_act_open_app
        ScenarioEngine.ACT_SPEAK -> R.string.auto_act_speak
        ScenarioEngine.ACT_THEME -> R.string.auto_act_theme
        ScenarioEngine.ACT_INCOGNITO_ON -> R.string.auto_act_incognito_on
        ScenarioEngine.ACT_INCOGNITO_OFF -> R.string.auto_act_incognito_off
        ScenarioEngine.ACT_URL -> R.string.auto_act_url
        ScenarioEngine.ACT_NOTE -> R.string.auto_act_note
        else -> R.string.auto_action
    }
)

@Composable
private fun conditionHint(type: String): String = stringResource(
    when (type) {
        ScenarioEngine.COND_TIME -> R.string.auto_cond_hint_time
        ScenarioEngine.COND_DAY -> R.string.auto_cond_hint_day
        ScenarioEngine.COND_BATTERY -> R.string.auto_cond_hint_battery
        ScenarioEngine.COND_WIFI -> R.string.auto_cond_hint_wifi
        ScenarioEngine.COND_INTERNET -> R.string.auto_cond_hint_internet
        ScenarioEngine.COND_NOTIFICATION -> R.string.auto_cond_hint_notification
        ScenarioEngine.COND_APP_OPEN -> R.string.auto_cond_hint_app_open
        ScenarioEngine.COND_WAKE_WORD -> R.string.auto_cond_hint_wake_word
        else -> R.string.auto_condition
    }
)

@Composable
private fun actionHint(type: String): String = stringResource(
    when (type) {
        ScenarioEngine.ACT_NOTIFY -> R.string.auto_act_hint_notify
        ScenarioEngine.ACT_OPEN_APP -> R.string.auto_act_hint_open_app
        ScenarioEngine.ACT_SPEAK -> R.string.auto_act_hint_speak
        ScenarioEngine.ACT_THEME -> R.string.auto_act_hint_theme
        ScenarioEngine.ACT_INCOGNITO_ON, ScenarioEngine.ACT_INCOGNITO_OFF -> R.string.auto_act_hint_none
        ScenarioEngine.ACT_URL -> R.string.auto_act_hint_url
        ScenarioEngine.ACT_NOTE -> R.string.auto_act_hint_note
        else -> R.string.auto_action
    }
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

/**
 * Écran Automatisations : scénarios « si condition alors action » et
 * commandes personnalisées « quand je dis … alors faire … ».
 */
@Composable
fun AutomationScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { OrhunApp.database }
    val scenarios by remember { dao.scenarioDao().observeAll() }
        .collectAsState(initial = emptyList<ScenarioEntity>())
    val commands by remember { dao.customCommandDao().observeAll() }
        .collectAsState(initial = emptyList<CustomCommandEntity>())

    var name by remember { mutableStateOf("") }
    var condType by remember { mutableStateOf(ScenarioEngine.COND_TIME) }
    var condValue by remember { mutableStateOf("") }
    var actType by remember { mutableStateOf(ScenarioEngine.ACT_NOTIFY) }
    var actValue by remember { mutableStateOf("") }

    var phrase by remember { mutableStateOf("") }
    var action by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { ScenarioScheduler.reschedule(context) }

    val onAddScenario: () -> Unit = {
        val valueOptional = actType == ScenarioEngine.ACT_INCOGNITO_ON ||
            actType == ScenarioEngine.ACT_INCOGNITO_OFF
        if (name.isBlank() || (actValue.isBlank() && !valueOptional)) {
            Toast.makeText(context, R.string.auto_required, Toast.LENGTH_SHORT).show()
        } else {
            val entity = ScenarioEntity(
                name = name.trim(),
                conditionType = condType,
                conditionValue = condValue.trim(),
                actionType = actType,
                actionValue = actValue.trim()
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

    val onAddCommand: () -> Unit = {
        if (phrase.isBlank() || action.isBlank()) {
            Toast.makeText(context, R.string.cmdperso_required, Toast.LENGTH_SHORT).show()
        } else {
            val entity = CustomCommandEntity(
                phrase = phrase.trim(),
                action = action.trim(),
                category = category.trim().ifBlank { "general" }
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
                withContext(Dispatchers.IO) {
                    parsed.forEach { (p, a) ->
                        dao.customCommandDao().insert(CustomCommandEntity(phrase = p, action = a))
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
                        withContext(Dispatchers.IO) {
                            dao.scenarioDao().update(scenario.copy(enabled = enabled))
                        }
                        ScenarioScheduler.reschedule(context)
                    }
                },
                onDelete = {
                    scope.launch {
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
                ScenarioScheduler.reschedule(context)
                Toast.makeText(context, R.string.auto_rescheduled, Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(stringResource(R.string.auto_reschedule)) }
        Spacer(Modifier.height(8.dp))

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
                    singleLine = true
                )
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
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Button(onClick = onAddScenario, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.auto_add))
                }
            }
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
        if (commands.isEmpty()) {
            Text(
                text = stringResource(R.string.auto_empty_commands),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        commands.forEach { command ->
            CommandRow(
                command = command,
                onToggle = { enabled ->
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            dao.customCommandDao().update(command.copy(enabled = enabled))
                        }
                    }
                },
                onDelete = {
                    scope.launch {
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
}
