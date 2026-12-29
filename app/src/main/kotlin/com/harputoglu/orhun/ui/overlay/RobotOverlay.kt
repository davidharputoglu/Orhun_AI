package com.harputoglu.orhun.ui.overlay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlin.math.abs
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.ui.BubbleTail
import com.harputoglu.orhun.ui.ComicBubble
import com.harputoglu.orhun.ui.RuneRing
import com.harputoglu.orhun.util.AvatarCatalog
import kotlinx.coroutines.delay
import java.io.File

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun RobotOverlay(
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit,
    onTapRobot: () -> Unit,
    onDoubleTapRobot: () -> Unit,
    onLongPressRobot: () -> Unit,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onAllowOnline: () -> Unit,
    onRefuseOnline: () -> Unit,
    onMic: () -> Unit,
    onClosePanels: () -> Unit,
    onCycleSize: () -> Unit,
    onOpenSettings: () -> Unit,
    onChooseImage: () -> Unit,
    onHideRobot: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(RobotState.inputOpen) {
        if (RobotState.inputOpen) {
            delay(150)
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        } else {
            keyboard?.hide()
        }
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(RobotState.sizeDp.dp)
                // Incognito : overlay discret (opacité réduite) avec bordure rouge.
                .alpha(if (RobotState.incognito) minOf(RobotState.opacity, 0.55f) else RobotState.opacity)
                .then(if (RobotState.incognito) Modifier.border(BorderStroke(3.dp, Color(0xFFD32F2F)), CircleShape) else Modifier)
                .clip(CircleShape)
                .background(Color(0x33FFFFFF))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDrag = { change, dragAmount ->
                            change.consume()
                            onDrag(dragAmount.x, dragAmount.y)
                        },
                        onDragEnd = { onDragEnd() },
                        onDragCancel = { onDragEnd() }
                    )
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onTapRobot() },
                        onDoubleTap = { onDoubleTapRobot() },
                        onLongPress = { onLongPressRobot() }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val showRuneAvatar = RobotState.imagePath == null &&
                RobotState.avatarId == AvatarCatalog.RUNES_ID
            if (showRuneAvatar) {
                RuneRing(
                    modifier = Modifier.fillMaxSize(),
                    thinking = RobotState.thinking,
                    contentDescription = stringResource(R.string.avatar_runes)
                )
            } else {
                val model: Any = RobotState.imagePath?.let { File(it) }
                    ?: AvatarCatalog.drawableFor(RobotState.avatarId)
                AsyncImage(
                    model = model,
                    contentDescription = stringResource(R.string.robot_desc),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
                if (RobotState.thinking) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x66000000)),
                        contentAlignment = Alignment.Center
                    ) {
                        RuneRing(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(if (RobotState.sizeDp <= 56) 3.dp else 8.dp),
                            thinking = true,
                            contentDescription = stringResource(R.string.ai_thinking),
                            showBackground = false
                        )
                    }
                }
            }
        }

        if (RobotState.consentOpen) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 4.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .width(288.dp)
                        .padding(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.online_ai_consent_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(
                            if (RobotState.consentAskMode) R.string.online_ai_consent_ask
                            else R.string.online_ai_consent_general
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onRefuseOnline) {
                            Text(stringResource(R.string.online_ai_consent_refuse))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(onClick = onAllowOnline) {
                            Text(stringResource(R.string.online_ai_consent_allow))
                        }
                    }
                }
            }
        }

        if (RobotState.menuOpen || RobotState.inputOpen) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 4.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .width(288.dp)
                        .padding(12.dp)
                ) {
                    if (RobotState.inputOpen) {
                        QuickInputPanel(
                            aiName = prefs.aiName,
                            focusRequester = focusRequester,
                            onSend = onSend,
                            onMic = onMic,
                            onClose = onClosePanels
                        )
                    } else {
                        QuickMenuPanel(
                            aiName = prefs.aiName,
                            sizeLabel = sizeLabel(RobotState.sizeDp),
                            onCycleSize = onCycleSize,
                            onChooseImage = onChooseImage,
                            onOpenSettings = onOpenSettings,
                            onHideRobot = onHideRobot
                        )
                    }
                }
            }
        }
        // Les bulles restent visibles après l'envoi, même quand le panneau de saisie est fermé.
        if (RobotState.statusMessage != null || RobotState.userMessage != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 4.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier
                        .width(288.dp)
                        .padding(12.dp)
                ) {
                    DialogueBubbles(onStop = onStop)
                }
            }
        }
    }
}

@Composable
private fun sizeLabel(sizeDp: Int): String = when (sizeDp) {
    48 -> stringResource(R.string.robot_size_tiny)
    80 -> stringResource(R.string.robot_size_small)
    120 -> stringResource(R.string.robot_size_medium)
    160 -> stringResource(R.string.robot_size_large)
    else -> stringResource(R.string.robot_size_dp_value, sizeDp)
}

@Composable
private fun QuickInputPanel(
    aiName: String,
    focusRequester: FocusRequester,
    onSend: (String) -> Unit,
    onMic: () -> Unit,
    onClose: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = aiName,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close))
        }
    }
    Spacer(modifier = Modifier.height(4.dp))
    OutlinedTextField(
        value = RobotState.inputText,
        onValueChange = { RobotState.inputText = it },
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester),
        placeholder = { Text(stringResource(R.string.overlay_input_hint)) },
        maxLines = 4,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = {
            val text = RobotState.inputText.trim()
            if (text.isNotEmpty()) onSend(text)
        })
    )
    Spacer(modifier = Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(onClick = onMic) {
            Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.overlay_voice))
        }
        Button(
            onClick = {
                val text = RobotState.inputText.trim()
                if (text.isNotEmpty()) onSend(text)
            },
            enabled = RobotState.inputText.isNotBlank()
        ) {
            Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.overlay_send))
        }
    }
}

/** Bulles de discussion : la réponse d'Orhun puis la question de l'utilisateur. */
@Composable
private fun DialogueBubbles(onStop: () -> Unit) {
    if (RobotState.statusMessage == null && RobotState.userMessage == null) return
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        key("orhun-reply") {
            RobotState.statusMessage?.let { message ->
                val written = RobotState.writtenChars.coerceIn(0, message.length)
                val isWriting = written < message.length
                val visible = if (isWriting) message.take(written) else message
                val bubbleScroll = rememberScrollState()
                LaunchedEffect(visible.length) {
                    runCatching { bubbleScroll.scrollTo(bubbleScroll.maxValue) }
                }
                // Bulle d'Orhun : pointe vers le robot, texte écrit au fil de la voix.
                var swipeX by remember { mutableStateOf(0f) }
                ComicBubble(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { RobotState.dismissDialogue() }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { swipeX = 0f },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    swipeX += dragAmount
                                },
                                onDragEnd = {
                                    if (abs(swipeX) > 80f) RobotState.dismissDialogue()
                                    swipeX = 0f
                                },
                                onDragCancel = { swipeX = 0f }
                            )
                        },
                    fill = MaterialTheme.colorScheme.surface,
                    ink = MaterialTheme.colorScheme.onSurface,
                    tail = BubbleTail.TOP
                ) {
                    Column(
                        modifier = Modifier
                            .heightIn(max = 180.dp)
                            .verticalScroll(bubbleScroll)
                    ) {
                        Text(
                            text = if (isWriting) visible + "▍" else visible,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
        key("user-said") {
            RobotState.userMessage?.let { said ->
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                    // Bulle de l'utilisateur : à droite, comme dans l'écran Assistant.
                    ComicBubble(
                        modifier = Modifier.widthIn(max = 240.dp),
                        fill = MaterialTheme.colorScheme.primaryContainer,
                        ink = MaterialTheme.colorScheme.onPrimaryContainer,
                        tail = BubbleTail.END
                    ) {
                        Text(
                            text = said,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }
        if (RobotState.thinking) {
            OutlinedButton(
                onClick = onStop,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.ai_stop))
            }
        }
    }
}

@Composable
private fun QuickMenuPanel(
    aiName: String,
    sizeLabel: String,
    onCycleSize: () -> Unit,
    onChooseImage: () -> Unit,
    onOpenSettings: () -> Unit,
    onHideRobot: () -> Unit
) {
    Text(
        text = aiName,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
    )
    MenuRow(
        icon = Icons.Default.Straighten,
        label = stringResource(R.string.overlay_menu_size, sizeLabel),
        onClick = onCycleSize
    )
    MenuRow(
        icon = Icons.Default.Image,
        label = stringResource(R.string.overlay_menu_image),
        onClick = onChooseImage
    )
    MenuRow(
        icon = Icons.Default.Settings,
        label = stringResource(R.string.overlay_menu_settings),
        onClick = onOpenSettings
    )
    MenuRow(
        icon = Icons.Default.VisibilityOff,
        label = stringResource(R.string.overlay_menu_hide),
        onClick = onHideRobot
    )
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
