package com.harputoglu.orhun.ui

import android.content.Context
import android.media.MediaPlayer
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.ui.theme.OrhunTheme
import com.harputoglu.orhun.ui.tv.LocalTvMode
import com.harputoglu.orhun.util.AppLocale
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

class BroadcastActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val type = intent.getStringExtra("TYPE") ?: "NOTE"
        val content = intent.getStringExtra("CONTENT") ?: ""

        setContent {
            OrhunTheme(dynamicColor = false) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Black.copy(alpha = 0.8f)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        when (type) {
                            "NOTE" -> NoteDisplay(content)
                            "ANNOUNCEMENT" -> AnnouncementDisplay(content) { finish() }
                            "VOICE_ANNOUNCEMENT" -> VoiceAnnouncementDisplay(
                                audioUrl = intent.getStringExtra("AUDIO_URL") ?: "",
                                onFinished = {
                                    // Signaler la fin pour restaurer le son
                                    val controlIntent = android.content.Intent("com.harputoglu.orhun.MEDIA_CONTROL").apply {
                                        setPackage(packageName)
                                        putExtra("ACTION", "DUCK_END")
                                    }
                                    sendBroadcast(controlIntent)
                                    finish()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NoteDisplay(text: String) {
    Column(
        modifier = Modifier
            .padding(32.dp)
            .background(MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.large)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(R.string.broadcast_note_received),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 24.sp),
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun AnnouncementDisplay(text: String, onDismiss: () -> Unit) {
    val isTv = LocalTvMode.current
    val closeFocus = remember { FocusRequester() }
    LaunchedEffect(isTv) {
        if (isTv) runCatching { closeFocus.requestFocus() }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = text,
            color = Color.Yellow,
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(16.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onDismiss,
            modifier = Modifier.focusRequester(closeFocus)
        ) {
            Text(stringResource(R.string.action_close))
        }
    }
}

private suspend fun playAudioFromUrl(url: String): Boolean =
    suspendCancellableCoroutine { continuation ->
        if (url.isBlank()) {
            continuation.resume(false)
            return@suspendCancellableCoroutine
        }
        val player = MediaPlayer()
        fun finish(ok: Boolean) {
            runCatching { player.release() }
            if (continuation.isActive) continuation.resume(ok)
        }
        try {
            player.setDataSource(url)
            player.setOnPreparedListener { it.start() }
            player.setOnCompletionListener { finish(true) }
            player.setOnErrorListener { _, _, _ ->
                finish(false)
                true
            }
            continuation.invokeOnCancellation { finish(false) }
            player.prepareAsync()
        } catch (e: Exception) {
            finish(false)
        }
    }

@Composable
fun VoiceAnnouncementDisplay(audioUrl: String, onFinished: () -> Unit) {
    var failed by remember { mutableStateOf(false) }

    LaunchedEffect(audioUrl) {
        val ok = playAudioFromUrl(audioUrl)
        if (ok) {
            onFinished()
        } else {
            failed = true
        }
    }

    Column(
        modifier = Modifier
            .padding(32.dp)
            .background(MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.large)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(
                if (failed) R.string.broadcast_voice_failed else R.string.broadcast_voice_playing
            ),
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(16.dp))
        if (failed) {
            Button(onClick = onFinished) {
                Text(stringResource(R.string.action_close))
            }
        } else {
            CircularProgressIndicator()
        }
    }
}
