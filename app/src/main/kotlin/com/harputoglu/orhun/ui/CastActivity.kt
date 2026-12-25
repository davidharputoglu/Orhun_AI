package com.harputoglu.orhun.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.cast.CastClient
import com.harputoglu.orhun.cast.CastDiscovery
import com.harputoglu.orhun.cast.CastManager
import com.harputoglu.orhun.cast.CastMediaKind
import com.harputoglu.orhun.cast.CastMediaTypes
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.service.SyncDiscovery
import com.harputoglu.orhun.ui.theme.OrhunTheme
import com.harputoglu.orhun.util.OrhunTvMessage
import com.harputoglu.orhun.util.OrhunTvRemote
import com.harputoglu.orhun.util.AppLocale
import kotlinx.coroutines.launch

/** Écran d'envoi d'une ou plusieurs vidéos, images ou musiques vers Chromecast / Android TV. */
class CastActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val shared = readSharedMedia(intent)
        setContent {
            OrhunTheme(dynamicColor = false) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    CastScreen(
                        initialUri = shared?.uri,
                        initialMime = shared?.mime.orEmpty(),
                        initialTitle = shared?.title.orEmpty()
                    )
                }
            }
        }
    }

    private fun readSharedMedia(intent: Intent?): SharedMedia? {
        val value = intent ?: return null
        if (value.action != Intent.ACTION_SEND) return null
        val sharedType = value.type.orEmpty()
        if (CastMediaKind.fromMime(sharedType) == null) return null
        @Suppress("DEPRECATION")
        val uri = value.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) ?: value.data ?: return null
        val mime = sharedType.takeIf { it.isNotBlank() && it != "*/*" }
            ?: contentResolver.getType(uri).orEmpty()
        val name = displayName(this, uri).ifBlank {
            CastMediaTypes.inferMime(mime)?.let { CastMediaTypes.displayName(null, it) }.orEmpty()
        }
        return SharedMedia(uri, mime, name)
    }

    private data class SharedMedia(val uri: Uri, val mime: String, val title: String)
}

private data class QueueEntry(
    val id: Long,
    val uri: Uri? = null,
    val mime: String = "",
    val url: String = "",
    val title: String = ""
)

private const val CAST_MODE_MEDIA = "media"
private const val CAST_MODE_MESSAGE = "message"
private const val CAST_MODE_TV = "tv"

@Composable
private fun CastScreen(initialUri: Uri?, initialMime: String, initialTitle: String) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val devices by CastDiscovery.devices.collectAsState()
    val searching by CastDiscovery.searching.collectAsState()
    val orhunDevices by SyncDiscovery.devices.collectAsState()
    val orhunSearching by SyncDiscovery.searching.collectAsState()
    val scope = rememberCoroutineScope()

    var mode by rememberSaveable { mutableStateOf(CAST_MODE_MEDIA) }
    var messageText by rememberSaveable { mutableStateOf("") }
    var selectedOrhunKey by remember { mutableStateOf<String?>(null) }
    var manualOrhun by remember { mutableStateOf("") }

    var queue by remember {
        mutableStateOf(
            if (initialUri != null) {
                listOf(QueueEntry(1L, uri = initialUri, mime = initialMime, title = initialTitle))
            } else {
                emptyList()
            }
        )
    }
    var nextId by remember { mutableStateOf(if (initialUri != null) 2L else 1L) }
    var url by remember { mutableStateOf("") }
    var selectedHost by remember { mutableStateOf<String?>(null) }
    var manualIp by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var casting by remember { mutableStateOf(CastManager.hasActiveCast) }
    var status by remember { mutableStateOf("") }
    val incognito = prefs.incognito

    DisposableEffect(mode) {
        if (mode == CAST_MODE_MEDIA) {
            SyncDiscovery.stop()
            CastDiscovery.start(context)
        } else {
            CastDiscovery.stop()
            SyncDiscovery.start(context)
        }
        onDispose {
            if (mode == CAST_MODE_MEDIA) CastDiscovery.stop() else SyncDiscovery.stop()
        }
    }

    LaunchedEffect(devices) {
        if (selectedHost == null || devices.none { it.host == selectedHost }) {
            selectedHost = devices.firstOrNull()?.host
        }
    }

    LaunchedEffect(orhunDevices) {
        val current = selectedOrhunKey
        if (current == null || orhunDevices.none { "${it.host}:${it.port}" == current }) {
            selectedOrhunKey = orhunDevices.firstOrNull()?.let { "${it.host}:${it.port}" }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            val added = uris.map { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val name = displayName(context, uri)
                val type = context.contentResolver.getType(uri).takeIf { !it.isNullOrBlank() }
                    ?: CastMediaTypes.inferMime(name).orEmpty()
                QueueEntry(nextId++, uri = uri, mime = type, title = name)
            }
            queue = queue + added
            status = ""
        }
    }

    fun sendControl(action: CastClient.PlaybackAction) {
        if (busy) return
        scope.launch {
            busy = true
            val result = CastManager.control(context, action)
            busy = false
            status = if (result.ok) {
                context.getString(R.string.cast_control_done)
            } else {
                context.getString(R.string.cast_error, result.message)
            }
        }
    }

    fun chosenOrhunTarget(): SyncDiscovery.FoundDevice? {
        val manual = manualOrhun.trim()
        return if (manual.isNotEmpty()) {
            parseOrhunTarget(manual)?.let { (host, port) ->
                SyncDiscovery.FoundDevice(manual, host, port)
            }
        } else {
            orhunDevices.firstOrNull { "${it.host}:${it.port}" == selectedOrhunKey }
        }
    }

    fun sendOrhunMessage() {
        if (busy) return
        val chosen = chosenOrhunTarget()
        when {
            incognito -> status = context.getString(R.string.cast_error_incognito)
            messageText.isBlank() -> status = context.getString(R.string.cast_message_empty)
            chosen == null -> status = context.getString(R.string.cast_message_no_device)
            else -> {
                scope.launch {
                    busy = true
                    status = context.getString(R.string.cast_message_sending)
                    val result = OrhunTvMessage.send(context, chosen.host, chosen.port, messageText)
                    busy = false
                    status = if (result.ok) {
                        context.getString(R.string.cast_message_sent, chosen.name)
                    } else {
                        context.getString(R.string.cast_error, result.message)
                    }
                }
            }
        }
    }

    fun sendTvCommand(action: OrhunTvRemote.Action, argument: String = "") {
        if (busy) return
        val chosen = chosenOrhunTarget()
        when {
            incognito -> status = context.getString(R.string.cast_error_incognito)
            chosen == null -> status = context.getString(R.string.cast_message_no_device)
            else -> {
                scope.launch {
                    busy = true
                    status = context.getString(R.string.cast_tv_sending)
                    val result = OrhunTvRemote.send(context, chosen.host, chosen.port, action, argument)
                    busy = false
                    status = if (result.ok) {
                        context.getString(R.string.cast_tv_sent, chosen.name)
                    } else {
                        context.getString(R.string.cast_error, result.message)
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.cast_activity_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.cast_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = mode == CAST_MODE_MEDIA,
                onClick = { mode = CAST_MODE_MEDIA; status = "" },
                label = { Text(stringResource(R.string.cast_mode_media)) }
            )
            FilterChip(
                selected = mode == CAST_MODE_MESSAGE,
                onClick = { mode = CAST_MODE_MESSAGE; status = "" },
                label = { Text(stringResource(R.string.cast_mode_message)) }
            )
            FilterChip(
                selected = mode == CAST_MODE_TV,
                onClick = { mode = CAST_MODE_TV; status = "" },
                label = { Text(stringResource(R.string.cast_mode_tv)) }
            )
        }

        if (mode == CAST_MODE_MEDIA) {
        // Appareils
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.cast_devices_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.cast_devices_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (devices.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        devices.forEach { device ->
                            FilterChip(
                                selected = selectedHost == device.host && manualIp.isBlank(),
                                onClick = {
                                    selectedHost = device.host
                                    manualIp = ""
                                },
                                label = { Text(device.name) }
                            )
                        }
                    }
                }
                if (devices.isEmpty()) {
                    Text(
                        text = stringResource(
                            if (searching) R.string.cast_searching else R.string.cast_no_device
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        if (searching) CastDiscovery.stop() else CastDiscovery.start(context)
                    }) {
                        Text(
                            stringResource(
                                if (searching) R.string.cast_search_stop else R.string.cast_search
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = manualIp,
                    onValueChange = { manualIp = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.cast_manual_ip_label)) },
                    placeholder = { Text(stringResource(R.string.cast_manual_ip_hint)) }
                )
            }
        }

        // Médias : file d'envoi
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.cast_media_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = {
                        picker.launch(arrayOf("video/*", "image/*", "audio/*"))
                    },
                    enabled = !busy
                ) {
                    Text(
                        stringResource(
                            if (queue.isEmpty()) R.string.cast_choose_file
                            else R.string.cast_choose_file_again
                        )
                    )
                }
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !busy,
                    label = { Text(stringResource(R.string.cast_url_label)) }
                )
                OutlinedButton(
                    onClick = {
                        val raw = url.trim()
                        val mime = CastMediaTypes.inferMime(raw)
                        val invalidUrl = raw.any { it.isWhitespace() } ||
                            !(raw.startsWith("http://", true) || raw.startsWith("https://", true))
                        if (invalidUrl) {
                            status = context.getString(R.string.cast_error_bad_url)
                        } else if (mime == null || CastMediaKind.fromMime(mime) == null) {
                            status = context.getString(R.string.cast_error_bad_media)
                        } else {
                            val title = raw.substringBefore('?').substringBefore('#')
                                .substringAfterLast('/')
                                .ifBlank { CastMediaTypes.displayName(null, mime) }
                            queue = queue + QueueEntry(nextId++, mime = mime, url = raw, title = title)
                            url = ""
                            status = ""
                        }
                    },
                    enabled = !busy && url.isNotBlank()
                ) {
                    Text(stringResource(R.string.cast_add_url))
                }

                if (queue.isEmpty()) {
                    Text(
                        text = stringResource(R.string.cast_queue_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = stringResource(R.string.cast_queue_count, queue.size),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    queue.forEachIndexed { index, item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val label = item.title.ifBlank {
                                    if (item.uri == null) "URL" else CastMediaTypes.displayName(null, item.mime)
                                }
                                Text(
                                    text = "${index + 1}. $label",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (item.uri != null) item.mime.ifBlank { "média" } else item.url,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = { queue = queue.filterNot { it.id == item.id } },
                                enabled = !busy
                            ) {
                                Text(stringResource(R.string.cast_remove))
                            }
                        }
                    }
                    TextButton(
                        onClick = { queue = emptyList() },
                        enabled = !busy
                    ) {
                        Text(stringResource(R.string.cast_clear_all))
                    }
                }
            }
        }

        // Commandes de lecture Cast
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.cast_controls_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { sendControl(CastClient.PlaybackAction.RESUME) },
                        enabled = !busy && casting
                    ) {
                        Text(stringResource(R.string.cast_resume))
                    }
                    OutlinedButton(
                        onClick = { sendControl(CastClient.PlaybackAction.PAUSE) },
                        enabled = !busy && casting
                    ) {
                        Text(stringResource(R.string.cast_pause))
                    }
                    OutlinedButton(
                        onClick = { sendControl(CastClient.PlaybackAction.STOP) },
                        enabled = !busy && casting
                    ) {
                        Text(stringResource(R.string.cast_stop_playback))
                    }
                    OutlinedButton(
                        onClick = { sendControl(CastClient.PlaybackAction.SEEK_BACKWARD) },
                        enabled = !busy && casting
                    ) {
                        Text(stringResource(R.string.cast_seek_backward))
                    }
                    OutlinedButton(
                        onClick = { sendControl(CastClient.PlaybackAction.SEEK_FORWARD) },
                        enabled = !busy && casting
                    ) {
                        Text(stringResource(R.string.cast_seek_forward))
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = {
                    val snapshot = queue
                    val manual = manualIp.trim()
                    val chosen: CastDiscovery.Device? = if (manual.isNotEmpty()) {
                        parseManualTarget(manual)?.let { (host, port) ->
                            CastDiscovery.Device(manual, host, port)
                        }
                    } else {
                        devices.firstOrNull { it.host == selectedHost }
                    }
                    when {
                        incognito -> status = context.getString(R.string.cast_error_incognito)
                        snapshot.isEmpty() -> status = context.getString(R.string.cast_error_no_media)
                        chosen == null -> status = context.getString(R.string.cast_error_no_device)
                        else -> {
                            scope.launch {
                                busy = true
                                status = context.getString(R.string.cast_sending)
                                val result = CastManager.cast(
                                    context = context,
                                    host = chosen.host,
                                    port = chosen.port,
                                    specs = snapshot.map {
                                        CastManager.Spec(
                                            uri = it.uri,
                                            mime = it.mime,
                                            url = it.url,
                                            title = it.title
                                        )
                                    }
                                )
                                busy = false
                                casting = CastManager.hasActiveCast
                                status = if (result.ok) {
                                    when {
                                        result.queueFallback -> context.getString(
                                            R.string.cast_queue_fallback,
                                            chosen.name
                                        )
                                        snapshot.size == 1 -> context.getString(R.string.cast_sent, chosen.name)
                                        else -> context.getString(
                                            R.string.cast_sent_many,
                                            snapshot.size,
                                            chosen.name
                                        )
                                    }
                                } else {
                                    context.getString(R.string.cast_error, result.message)
                                }
                            }
                        }
                    }
                },
                enabled = !busy
            ) {
                Text(stringResource(R.string.cast_send))
            }
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        busy = true
                        val result = CastManager.stop(context)
                        busy = false
                        if (result.ok) {
                            casting = false
                            status = context.getString(R.string.cast_stopped)
                        } else {
                            casting = CastManager.hasActiveCast
                            status = context.getString(R.string.cast_error, result.message)
                        }
                    }
                },
                enabled = !busy && casting
            ) {
                Text(stringResource(R.string.cast_stop))
            }
        }
        } else if (mode == CAST_MODE_MESSAGE) {
            OrhunMessageModeContent(
                devices = orhunDevices,
                searching = orhunSearching,
                incognito = incognito,
                busy = busy,
                message = messageText,
                onMessageChange = { messageText = it },
                selectedKey = selectedOrhunKey,
                onSelectKey = { key ->
                    selectedOrhunKey = key
                    manualOrhun = ""
                },
                manualTarget = manualOrhun,
                onManualTargetChange = { manualOrhun = it },
                onSearch = {
                    if (orhunSearching) SyncDiscovery.stop() else SyncDiscovery.start(context)
                },
                onSend = { sendOrhunMessage() }
            )
        } else {
            OrhunTvRemoteModeContent(
                devices = orhunDevices,
                searching = orhunSearching,
                incognito = incognito,
                busy = busy,
                selectedKey = selectedOrhunKey,
                onSelectKey = { key ->
                    selectedOrhunKey = key
                    manualOrhun = ""
                },
                manualTarget = manualOrhun,
                onManualTargetChange = { manualOrhun = it },
                onSearch = {
                    if (orhunSearching) SyncDiscovery.stop() else SyncDiscovery.start(context)
                },
                onTab = { tab -> sendTvCommand(OrhunTvRemote.Action.OPEN_TAB, tab.key) },
                onAction = { action -> sendTvCommand(action) }
            )
        }
        if (status.isNotBlank()) {
            Text(
                text = status,
                style = MaterialTheme.typography.bodyMedium,
                color = if (status.startsWith(context.getString(R.string.cast_error).substringBefore('%'))) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun OrhunMessageModeContent(
    devices: List<SyncDiscovery.FoundDevice>,
    searching: Boolean,
    incognito: Boolean,
    busy: Boolean,
    message: String,
    onMessageChange: (String) -> Unit,
    selectedKey: String?,
    onSelectKey: (String) -> Unit,
    manualTarget: String,
    onManualTargetChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSend: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.cast_message_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (incognito) {
                Text(
                    text = stringResource(R.string.cast_error_incognito),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.cast_message_devices_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.cast_message_devices_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (devices.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    devices.forEach { device ->
                        val key = "${device.host}:${device.port}"
                        FilterChip(
                            selected = selectedKey == key && manualTarget.isBlank(),
                            onClick = { onSelectKey(key) },
                            label = { Text(device.name) }
                        )
                    }
                }
            }
            if (devices.isEmpty()) {
                Text(
                    text = stringResource(
                        if (searching) R.string.cast_searching else R.string.cast_message_no_device
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Button(onClick = onSearch) {
                Text(
                    stringResource(
                        if (searching) R.string.cast_search_stop else R.string.cast_search
                    )
                )
            }
            OutlinedTextField(
                value = manualTarget,
                onValueChange = onManualTargetChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.cast_message_manual_label)) },
                placeholder = { Text(stringResource(R.string.cast_message_manual_hint)) }
            )
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.cast_message_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = message,
                onValueChange = onMessageChange,
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy,
                minLines = 3,
                maxLines = 6,
                label = { Text(stringResource(R.string.cast_message_label)) }
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSend,
                    enabled = !busy && message.isNotBlank()
                ) {
                    Text(stringResource(R.string.cast_message_send))
                }
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }
        }
    }
}

@Composable
private fun OrhunTvRemoteModeContent(
    devices: List<SyncDiscovery.FoundDevice>,
    searching: Boolean,
    incognito: Boolean,
    busy: Boolean,
    selectedKey: String?,
    onSelectKey: (String) -> Unit,
    manualTarget: String,
    onManualTargetChange: (String) -> Unit,
    onSearch: () -> Unit,
    onTab: (OrhunTvRemote.Tab) -> Unit,
    onAction: (OrhunTvRemote.Action) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = stringResource(R.string.cast_tv_help),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (incognito) {
                Text(
                    text = stringResource(R.string.cast_error_incognito),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.cast_message_devices_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(R.string.cast_message_devices_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (devices.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    devices.forEach { device ->
                        val key = "${device.host}:${device.port}"
                        FilterChip(
                            selected = selectedKey == key && manualTarget.isBlank(),
                            onClick = { onSelectKey(key) },
                            label = { Text(device.name) }
                        )
                    }
                }
            }
            if (devices.isEmpty()) {
                Text(
                    text = stringResource(
                        if (searching) R.string.cast_searching else R.string.cast_message_no_device
                    ),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Button(onClick = onSearch) {
                Text(
                    stringResource(
                        if (searching) R.string.cast_search_stop else R.string.cast_search
                    )
                )
            }
            OutlinedTextField(
                value = manualTarget,
                onValueChange = onManualTargetChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.cast_message_manual_label)) },
                placeholder = { Text(stringResource(R.string.cast_message_manual_hint)) }
            )
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.cast_tv_screens_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onTab(OrhunTvRemote.Tab.HOME) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.cast_tv_screen_home)) }
                OutlinedButton(
                    onClick = { onTab(OrhunTvRemote.Tab.NOTES) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.cast_tv_screen_notes)) }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onTab(OrhunTvRemote.Tab.WRITER) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.cast_tv_screen_writer)) }
                OutlinedButton(
                    onClick = { onTab(OrhunTvRemote.Tab.AI) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.cast_tv_screen_ai)) }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onTab(OrhunTvRemote.Tab.TOOLS) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.cast_tv_screen_tools)) }
                OutlinedButton(
                    onClick = { onTab(OrhunTvRemote.Tab.AUTOMATION) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.cast_tv_screen_automation)) }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onTab(OrhunTvRemote.Tab.PROFILES) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.cast_tv_screen_profiles)) }
                OutlinedButton(
                    onClick = { onTab(OrhunTvRemote.Tab.SETTINGS) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f)
                ) { Text(stringResource(R.string.cast_tv_screen_settings)) }
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.cast_tv_actions_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onAction(OrhunTvRemote.Action.VOLUME_UP) },
                    enabled = !busy
                ) { Text(stringResource(R.string.cast_tv_volume_up)) }
                OutlinedButton(
                    onClick = { onAction(OrhunTvRemote.Action.VOLUME_DOWN) },
                    enabled = !busy
                ) { Text(stringResource(R.string.cast_tv_volume_down)) }
                OutlinedButton(
                    onClick = { onAction(OrhunTvRemote.Action.MEDIA_PLAY) },
                    enabled = !busy
                ) { Text(stringResource(R.string.cast_tv_media_play)) }
                OutlinedButton(
                    onClick = { onAction(OrhunTvRemote.Action.MEDIA_PAUSE) },
                    enabled = !busy
                ) { Text(stringResource(R.string.cast_tv_media_pause)) }
            }
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }
    }
}

private fun parseOrhunTarget(input: String): Pair<String, Int>? {
    val clean = input.trim()
        .removePrefix("http://")
        .removePrefix("https://")
        .substringBefore('/')
    if (clean.isEmpty() || clean.any { it.isWhitespace() }) return null
    val colon = clean.lastIndexOf(':')
    if (colon <= 0 || colon == clean.length - 1) return null
    val host = clean.substring(0, colon)
    val port = clean.substring(colon + 1).toIntOrNull() ?: return null
    if (host.isEmpty() || !host.all { it.isLetterOrDigit() || it == '.' || it == '-' }) return null
    if (port !in 1..65535) return null
    return host to port
}

private fun displayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) {
                    val name = cursor.getString(0)
                    if (!name.isNullOrBlank()) return name
                }
            }
    }
    return uri.lastPathSegment?.substringAfterLast('/').orEmpty()
}

private fun parseManualTarget(input: String): Pair<String, Int>? {
    val clean = input.trim()
        .removePrefix("http://")
        .removePrefix("https://")
        .substringBefore('/')
    if (clean.isEmpty() || clean.any { it.isWhitespace() }) return null
    val host = clean.substringBefore(':')
    if (host.isEmpty() || !host.all { it.isLetterOrDigit() || it == '.' || it == '-' }) return null
    val portText = clean.substringAfter(':', "")
    val port = if (portText.isEmpty()) 8009 else portText.toIntOrNull() ?: return null
    if (port !in 1..65535) return null
    return host to port
}
