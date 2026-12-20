package com.harputoglu.orhun.ui

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.OrhunNotificationListener
import com.harputoglu.orhun.util.ActionLogger
import com.harputoglu.orhun.util.Diagnostics
import com.harputoglu.orhun.util.SmartReply
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Notifications reçues : suggestions de réponses locales et envoi direct.
 * Contient aussi le diagnostic (rapport de bug partageable, journal des actions).
 */
@Composable
fun NotificationsScreen() {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()
    val notifications by OrhunNotificationListener.notifications.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    var enabled by remember { mutableStateOf(OrhunNotificationListener.isEnabled(context)) }
    var replies by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                enabled = OrhunNotificationListener.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.notif_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.notif_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (!enabled) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.notif_access_needed),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }) {
                        Text(stringResource(R.string.notif_open_settings))
                    }
                }
            }
        }

        if (notifications.isEmpty()) {
            Text(
                text = stringResource(R.string.notif_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        notifications.forEach { item ->
            key(item.key) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = item.appLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = timeFmt.format(Date(item.postedAt)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (item.title.isNotBlank()) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (item.text.isNotBlank()) {
                            Text(
                                text = item.text,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (item.canReply) {
                            val source = item.text.ifBlank { item.title }
                            val suggestions = remember(item.key, source, prefs.uiLanguage) {
                                SmartReply.suggestions(source, prefs.uiLanguage)
                            }
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                suggestions.forEach { suggestion ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            val ok = OrhunNotificationListener.sendReply(item.key, suggestion)
                                            Toast.makeText(
                                                context,
                                                if (ok) R.string.notif_sent else R.string.notif_send_failed,
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        label = { Text(suggestion) }
                                    )
                                }
                            }
                            val draft = replies[item.key].orEmpty()
                            OutlinedTextField(
                                value = draft,
                                onValueChange = { value -> replies = replies + (item.key to value) },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text(stringResource(R.string.notif_reply_hint)) },
                                singleLine = true
                            )
                            Button(
                                onClick = {
                                    val ok = OrhunNotificationListener.sendReply(item.key, draft)
                                    Toast.makeText(
                                        context,
                                        if (ok) R.string.notif_sent else R.string.notif_send_failed,
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    if (ok) replies = replies - item.key
                                },
                                enabled = draft.isNotBlank()
                            ) {
                                Text(stringResource(R.string.notif_send))
                            }
                        }
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.diag_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.diag_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        runCatching {
                            val send = Diagnostics.shareReport(context)
                            context.startActivity(
                                Intent.createChooser(send, context.getString(R.string.diag_chooser))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }) {
                        Text(stringResource(R.string.diag_share))
                    }
                    OutlinedButton(onClick = {
                        scope.launch {
                            withContext(Dispatchers.IO) { ActionLogger.clear() }
                            Toast.makeText(context, R.string.diag_cleared, Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Text(stringResource(R.string.diag_clear_log))
                    }
                }
            }
        }
    }
}
