package com.harputoglu.orhun.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.OrhunApp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.data.local.entity.NoteEntity
import com.harputoglu.orhun.data.local.prefs.UserPreferences
import com.harputoglu.orhun.util.HandwritingRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Fenêtre d'écriture manuscrite : écrire un ou plusieurs caractères au doigt ou au stylet.
 * - suggestions pour le dernier caractère (insertion caractère par caractère) ;
 * - « Lire la ligne » reconnaît toute la ligne tracée, puis permet de l'insérer dans la
 *   saisie, de créer une note « Écriture manuscrite » ou d'exporter le dessin en PNG.
 * Tout est reconnu hors ligne sur l'appareil.
 */
@Composable
fun HandwritingDialog(
    onCharacter: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()
    val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    var current by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var candidates by remember { mutableStateOf<List<String>>(emptyList()) }
    var noMatch by remember { mutableStateOf(false) }
    var lineText by remember { mutableStateOf("") }
    var lineAttempted by remember { mutableStateOf(false) }
    var lineBusy by remember { mutableStateOf(false) }
    var lineShape by remember { mutableStateOf<String?>(null) }
    var mathResult by remember { mutableStateOf<String?>(null) }
    val ink = MaterialTheme.colorScheme.primary

    fun recognize() {
        val all = strokes.toList()
        if (all.isEmpty()) return
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching { HandwritingRecognizer.recognize(all, 3).map { it.text } }.getOrDefault(emptyList())
            }
            candidates = result
            noMatch = result.isEmpty()
        }
    }

    fun clear() {
        strokes.clear()
        current = emptyList()
        candidates = emptyList()
        noMatch = false
        lineText = ""
        lineAttempted = false
        lineShape = null
        mathResult = null
    }

    fun readLine() {
        val all = strokes.toList()
        if (all.isEmpty() || lineBusy) return
        lineBusy = true
        scope.launch {
            val outcome = withContext(Dispatchers.Default) {
                val recognized = runCatching { HandwritingRecognizer.recognizeLine(all) }.getOrDefault("")
                val shape = runCatching { HandwritingRecognizer.recognizeShape(all) }.getOrNull()
                val math = runCatching { HandwritingRecognizer.evaluateExpression(recognized) }.getOrNull()
                Triple(recognized, shape, math)
            }
            lineBusy = false
            lineAttempted = true
            lineText = outcome.first
            lineShape = outcome.second
            mathResult = outcome.third
        }
    }

    fun saveAsNote(text: String) {
        if (text.isBlank()) return
        if (prefs.incognito) {
            Toast.makeText(context, R.string.incognito_save_blocked, Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    OrhunApp.database.noteDao().insertNote(
                        NoteEntity(
                            title = context.getString(R.string.hand2_note_title),
                            content = text,
                            hasInk = true,
                            profileId = prefs.activeProfileId
                        )
                    )
                }.isSuccess
            }
            Toast.makeText(
                context,
                if (ok) R.string.hand2_note_saved else R.string.hand2_note_error,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun exportPng() {
        if (strokes.isEmpty()) return
        if (prefs.incognito) {
            Toast.makeText(context, R.string.incognito_export_blocked, Toast.LENGTH_SHORT).show()
            return
        }
        val folder = runCatching { saveStrokesPng(context, strokes.toList()) }.getOrNull()
        if (folder != null) {
            Toast.makeText(context, context.getString(R.string.hand2_png_saved, folder), Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(context, R.string.hand2_png_error, Toast.LENGTH_SHORT).show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.hand_title)) },
        text = {
            Column {
                Text(
                    text = stringResource(R.string.hand_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.hand2_line_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    current = listOf(offset.x to offset.y)
                                    candidates = emptyList()
                                    noMatch = false
                                    lineText = ""
                                    lineAttempted = false
                                    lineShape = null
                                    mathResult = null
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val p = change.position
                                    current = current + (p.x to p.y)
                                },
                                onDragEnd = {
                                    if (current.isNotEmpty()) {
                                        strokes.add(current)
                                        current = emptyList()
                                        recognize()
                                    }
                                },
                                onDragCancel = {
                                    if (current.isNotEmpty()) {
                                        strokes.add(current)
                                        current = emptyList()
                                        recognize()
                                    }
                                }
                            )
                        }
                ) {
                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                        fun drawStroke(points: List<Pair<Float, Float>>) {
                            if (points.isEmpty()) return
                            val path = ComposePath().apply {
                                moveTo(points[0].first, points[0].second)
                                for (i in 1 until points.size) {
                                    lineTo(points[i].first, points[i].second)
                                }
                            }
                            drawPath(
                                path = path,
                                color = ink,
                                style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                        strokes.forEach { drawStroke(it) }
                        drawStroke(current)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    FilledTonalButton(
                        onClick = { readLine() },
                        enabled = strokes.isNotEmpty() && !lineBusy,
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        Text(stringResource(R.string.hand2_line_read))
                    }
                    OutlinedButton(
                        onClick = { exportPng() },
                        enabled = strokes.isNotEmpty(),
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        Text(stringResource(R.string.hand2_export_png))
                    }
                }
                if (lineBusy) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.tools_weather_loading),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (lineText.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.hand2_line_result),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Text(
                        text = lineText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    mathResult?.let { result ->
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.sec2_wake_hand_math_result, result),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        FilledTonalButton(
                            onClick = { onCharacter(lineText) },
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Text(stringResource(R.string.hand2_insert_line))
                        }
                        OutlinedButton(
                            onClick = { saveAsNote(lineText) },
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            Text(stringResource(R.string.hand2_save_note))
                        }
                    }
                } else if (lineAttempted && !lineBusy && lineShape == null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.hand2_line_none),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                lineShape?.let { shape ->
                    Spacer(modifier = Modifier.height(6.dp))
                    val label = when (shape) {
                        "line" -> stringResource(R.string.sec2_wake_hand_shape_line)
                        "circle" -> stringResource(R.string.sec2_wake_hand_shape_circle)
                        "rectangle" -> stringResource(R.string.sec2_wake_hand_shape_rectangle)
                        "triangle" -> stringResource(R.string.sec2_wake_hand_shape_triangle)
                        else -> shape
                    }
                    Text(
                        text = stringResource(R.string.sec2_wake_hand_shape, label),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (candidates.isNotEmpty()) {
                    Text(stringResource(R.string.hand_candidates), style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row {
                        candidates.forEach { c ->
                            FilledTonalButton(
                                onClick = {
                                    onCharacter(c)
                                    clear()
                                },
                                modifier = Modifier.padding(end = 6.dp)
                            ) {
                                Text(c)
                            }
                        }
                    }
                }
                if (noMatch) {
                    Text(
                        text = stringResource(R.string.hand_none),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            if (lineText.isNotEmpty()) {
                TextButton(onClick = {
                    onCharacter(lineText)
                    clear()
                }) {
                    Text(stringResource(R.string.hand_insert))
                }
            } else if (candidates.isNotEmpty()) {
                TextButton(onClick = {
                    onCharacter(candidates.first())
                    clear()
                }) {
                    Text(stringResource(R.string.hand_insert))
                }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { clear() }) {
                    Text(stringResource(R.string.hand_clear))
                }
                Spacer(modifier = Modifier.width(4.dp))
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_close))
                }
            }
        }
    )
}

/**
 * Dessine les tracés sur un bitmap blanc et enregistre un PNG dans Téléchargements/Orhun.
 * Retourne le dossier (affiché dans le message) ou null en cas d'échec.
 */
private fun saveStrokesPng(context: Context, strokes: List<List<Pair<Float, Float>>>): String? {
    val width = 800
    val height = 400
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)
    val paint = Paint().apply {
        color = Color.BLACK
        strokeWidth = 10f
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        isAntiAlias = true
    }
    for (stroke in strokes) {
        if (stroke.isEmpty()) continue
        val path = Path()
        path.moveTo(stroke[0].first, stroke[0].second)
        for (i in 1 until stroke.size) {
            path.lineTo(stroke[i].first, stroke[i].second)
        }
        canvas.drawPath(path, paint)
    }
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "orhun_ecriture_${System.currentTimeMillis()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Download/Orhun")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    try {
        val stream = resolver.openOutputStream(uri) ?: return null
        stream.use { out ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) return null
        }
    } finally {
        bitmap.recycle()
    }
    values.clear()
    values.put(MediaStore.Images.Media.IS_PENDING, 0)
    resolver.update(uri, values, null, null)
    return "Téléchargements/Orhun"
}
