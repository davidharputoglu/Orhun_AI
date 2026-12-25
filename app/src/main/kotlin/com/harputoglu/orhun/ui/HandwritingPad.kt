package com.harputoglu.orhun.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.pdf.PdfDocument
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.harputoglu.orhun.ui.tv.LocalTvMode
import com.harputoglu.orhun.ui.tv.tvDpadKeys
import com.harputoglu.orhun.util.HandwritingRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Un trait manuscrit avec son style (couleur ARGB, épaisseur en pixels, opacité 0..1). */
data class InkStroke(
    val points: List<Pair<Float, Float>>,
    val color: Int = 0xFF000000.toInt(),
    val width: Float = 10f,
    val alpha: Float = 1f
)

/** Retire les traits qui passent à moins de [radius] pixels du point [point] (gomme). Fonction pure. */
fun eraseStrokesNear(
    strokes: List<InkStroke>,
    point: Pair<Float, Float>,
    radius: Float = 18f
): List<InkStroke> {
    val r2 = radius * radius
    return strokes.filterNot { stroke ->
        stroke.points.any { (x, y) ->
            val dx = x - point.first
            val dy = y - point.second
            dx * dx + dy * dy <= r2
        }
    }
}

/** Variante Android TV : saisie de texte avec la télécommande à la place du tracé tactile. */
@Composable
private fun TvHandwritingDialog(
    onCharacter: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.hand_title)) },
        text = {
            Column(modifier = Modifier.tvDpadKeys()) {
                Text(
                    text = stringResource(R.string.hand_tv_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(200) },
                    label = { Text(stringResource(R.string.hand_tv_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (text.isNotBlank()) {
                        onCharacter(text)
                        onDismiss()
                    }
                },
                enabled = text.isNotBlank()
            ) {
                Text(stringResource(R.string.hand_tv_insert))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

private val PEN_COLORS = listOf(
    0xFF000000.toInt(),
    0xFF1565C0.toInt(),
    0xFFC62828.toInt(),
    0xFF2E7D32.toInt(),
    0xFF6A1B9A.toInt()
)

/**
 * Fenêtre d'écriture manuscrite : écrire un ou plusieurs caractères au doigt ou au stylet.
 * - suggestions pour le dernier caractère (insertion caractère par caractère) ;
 * - « Lire la ligne » reconnaît toute la ligne tracée, puis permet de l'insérer dans la
 *   saisie, de créer une note « Écriture manuscrite » ou d'exporter le dessin en PNG/PDF ;
 * - couleur, épaisseur, opacité, gomme, annuler/rétablir, minuscules.
 * Tout est reconnu hors ligne sur l'appareil.
 */
@Composable
fun HandwritingDialog(
    onCharacter: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (LocalTvMode.current) {
        // Android TV : pas de tracé au doigt ; saisie au clavier TV à la télécommande.
        TvHandwritingDialog(onCharacter = onCharacter, onDismiss = onDismiss)
        return
    }
    val context = LocalContext.current
    val prefs = remember { UserPreferences(context) }
    val scope = rememberCoroutineScope()
    var strokes by remember { mutableStateOf<List<InkStroke>>(emptyList()) }
    var current by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    val undoStack = remember { mutableStateListOf<List<InkStroke>>() }
    val redoStack = remember { mutableStateListOf<List<InkStroke>>() }
    var candidates by remember { mutableStateOf<List<String>>(emptyList()) }
    var noMatch by remember { mutableStateOf(false) }
    var previewText by remember { mutableStateOf("") }
    var lineText by remember { mutableStateOf("") }
    var lineAttempted by remember { mutableStateOf(false) }
    var lineBusy by remember { mutableStateOf(false) }
    var lineShape by remember { mutableStateOf<String?>(null) }
    var mathResult by remember { mutableStateOf<String?>(null) }
    var penColor by remember { mutableStateOf(PEN_COLORS[0]) }
    var penWidth by remember { mutableStateOf(10f) }
    var penAlpha by remember { mutableStateOf(1f) }
    var eraser by remember { mutableStateOf(false) }
    var lowercaseMode by remember { mutableStateOf(false) }
    var eraserTouched by remember { mutableStateOf(false) }
    var previewJob by remember { mutableStateOf<Job?>(null) }
    val ink = MaterialTheme.colorScheme.primary

    fun pushUndo() {
        undoStack.add(strokes)
        redoStack.clear()
    }

    fun clearPreview() {
        previewJob?.cancel()
        previewText = ""
        candidates = emptyList()
        noMatch = false
        lineText = ""
        lineAttempted = false
        lineShape = null
        mathResult = null
    }

    fun refreshPreview(all: List<InkStroke>) {
        previewJob?.cancel()
        if (all.isEmpty()) {
            previewText = ""
            return
        }
        val points = all.map { it.points }
        previewJob = scope.launch {
            val text = withContext(Dispatchers.Default) {
                runCatching { HandwritingRecognizer.recognizeLine(points, lowercase = true) }.getOrDefault("")
            }
            previewText = text
        }
    }

    fun recognize() {
        val all = strokes
        if (all.isEmpty()) return
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    HandwritingRecognizer.recognize(all.map { it.points }, 3, lowercase = lowercaseMode)
                        .map { it.text }
                }.getOrDefault(emptyList())
            }
            candidates = result
            noMatch = result.isEmpty()
        }
    }

    fun addStroke(points: List<Pair<Float, Float>>) {
        pushUndo()
        strokes = strokes + InkStroke(points, penColor, penWidth, penAlpha)
        recognize()
        refreshPreview(strokes)
    }

    fun eraseAt(point: Pair<Float, Float>) {
        val updated = eraseStrokesNear(strokes, point)
        if (updated.size == strokes.size) return
        if (!eraserTouched) {
            pushUndo()
            eraserTouched = true
        }
        strokes = updated
        candidates = emptyList()
        noMatch = false
        refreshPreview(strokes)
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.add(strokes)
        strokes = undoStack.removeAt(undoStack.lastIndex)
        clearPreview()
        recognize()
        refreshPreview(strokes)
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.add(strokes)
        strokes = redoStack.removeAt(redoStack.lastIndex)
        clearPreview()
        recognize()
        refreshPreview(strokes)
    }

    fun clear() {
        if (strokes.isNotEmpty()) pushUndo()
        strokes = emptyList()
        current = emptyList()
        clearPreview()
    }

    fun readLine() {
        val all = strokes
        if (all.isEmpty() || lineBusy) return
        lineBusy = true
        val points = all.map { it.points }
        scope.launch {
            val outcome = withContext(Dispatchers.Default) {
                val recognized = runCatching {
                    HandwritingRecognizer.recognizeLine(points, lowercase = true)
                }.getOrDefault("")
                val shape = runCatching { HandwritingRecognizer.recognizeShape(points) }.getOrNull()
                val math = runCatching { HandwritingRecognizer.evaluateExpression(recognized) }.getOrNull()
                Triple(recognized, shape, math)
            }
            lineBusy = false
            lineAttempted = true
            lineText = outcome.first
            lineShape = outcome.second
            mathResult = outcome.third
            if (lineText.isNotBlank()) previewText = lineText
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
        val folder = runCatching { saveStrokesPng(context, strokes) }.getOrNull()
        if (folder != null) {
            Toast.makeText(context, context.getString(R.string.hand2_png_saved, folder), Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(context, R.string.hand2_png_error, Toast.LENGTH_SHORT).show()
        }
    }

    fun exportPdf() {
        if (strokes.isEmpty()) return
        if (prefs.incognito) {
            Toast.makeText(context, R.string.incognito_export_blocked, Toast.LENGTH_SHORT).show()
            return
        }
        val folder = runCatching { saveStrokesPdf(context, strokes) }.getOrNull()
        if (folder != null) {
            Toast.makeText(context, context.getString(R.string.hand3_pdf_saved, folder), Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(context, R.string.hand3_pdf_error, Toast.LENGTH_SHORT).show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.hand_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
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
                        .pointerInput(eraser) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val p = offset.x to offset.y
                                    eraserTouched = false
                                    if (eraser) {
                                        current = emptyList()
                                        eraseAt(p)
                                    } else {
                                        current = listOf(p)
                                        candidates = emptyList()
                                        noMatch = false
                                        lineText = ""
                                        lineAttempted = false
                                        lineShape = null
                                        mathResult = null
                                    }
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val p = change.position.x to change.position.y
                                    if (eraser) {
                                        eraseAt(p)
                                    } else {
                                        current = current + p
                                    }
                                },
                                onDragEnd = {
                                    if (!eraser && current.isNotEmpty()) {
                                        val done = current
                                        current = emptyList()
                                        addStroke(done)
                                    } else if (eraser) {
                                        refreshPreview(strokes)
                                    }
                                },
                                onDragCancel = {
                                    if (!eraser && current.isNotEmpty()) {
                                        val done = current
                                        current = emptyList()
                                        addStroke(done)
                                    }
                                }
                            )
                        }
                ) {
                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                        fun drawInk(points: List<Pair<Float, Float>>, color: Int, width: Float, alpha: Float) {
                            if (points.isEmpty()) return
                            val path = ComposePath().apply {
                                moveTo(points[0].first, points[0].second)
                                for (i in 1 until points.size) {
                                    lineTo(points[i].first, points[i].second)
                                }
                            }
                            drawPath(
                                path = path,
                                color = androidx.compose.ui.graphics.Color(color).copy(alpha = alpha.coerceIn(0f, 1f)),
                                style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                        strokes.forEach { s -> drawInk(s.points, s.color, s.width, s.alpha) }
                        if (current.isNotEmpty()) drawInk(current, penColor, penWidth, penAlpha)
                    }
                }

                // ----- Style du trait : couleur, épaisseur, opacité, mode -----
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PEN_COLORS.forEach { c ->
                        Box(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(androidx.compose.ui.graphics.Color(c))
                                .then(
                                    if (penColor == c && !eraser) {
                                        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                    } else Modifier
                                )
                                .clickable {
                                    penColor = c
                                    eraser = false
                                }
                        )
                    }
                    StyleChip(
                        label = stringResource(R.string.hand3_thin),
                        selected = penWidth <= 6f,
                        onClick = { penWidth = 5f; eraser = false }
                    )
                    StyleChip(
                        label = stringResource(R.string.hand3_medium),
                        selected = penWidth > 6f && penWidth < 14f,
                        onClick = { penWidth = 10f; eraser = false }
                    )
                    StyleChip(
                        label = stringResource(R.string.hand3_thick),
                        selected = penWidth >= 14f,
                        onClick = { penWidth = 18f; eraser = false }
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StyleChip(
                        label = stringResource(R.string.hand3_opacity_half),
                        selected = penAlpha <= 0.55f,
                        onClick = { penAlpha = 0.5f }
                    )
                    StyleChip(
                        label = stringResource(R.string.hand3_opacity_high),
                        selected = penAlpha > 0.55f && penAlpha < 0.95f,
                        onClick = { penAlpha = 0.75f }
                    )
                    StyleChip(
                        label = stringResource(R.string.hand3_opacity_full),
                        selected = penAlpha >= 0.95f,
                        onClick = { penAlpha = 1f }
                    )
                    StyleChip(
                        label = if (eraser) stringResource(R.string.hand3_pen) else stringResource(R.string.hand3_eraser),
                        selected = eraser,
                        onClick = { eraser = !eraser; current = emptyList() }
                    )
                    StyleChip(
                        label = stringResource(
                            if (lowercaseMode) R.string.hand3_lowercase_on else R.string.hand3_lowercase_off
                        ),
                        selected = lowercaseMode,
                        onClick = { lowercaseMode = !lowercaseMode; recognize() }
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                if (previewText.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.hand3_preview, previewText),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    OutlinedButton(
                        onClick = { undo() },
                        enabled = undoStack.isNotEmpty(),
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        Text(stringResource(R.string.hand3_undo))
                    }
                    OutlinedButton(
                        onClick = { redo() },
                        enabled = redoStack.isNotEmpty(),
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        Text(stringResource(R.string.hand3_redo))
                    }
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
                    OutlinedButton(
                        onClick = { exportPdf() },
                        enabled = strokes.isNotEmpty(),
                        modifier = Modifier.padding(end = 6.dp)
                    ) {
                        Text(stringResource(R.string.hand3_export_pdf))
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
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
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

@Composable
private fun StyleChip(label: String, selected: Boolean, onClick: () -> Unit) {
    if (selected) {
        FilledTonalButton(
            onClick = onClick,
            modifier = Modifier.padding(end = 6.dp)
        ) { Text(label) }
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier.padding(end = 6.dp)
        ) { Text(label) }
    }
}

private fun paintFor(stroke: InkStroke): Paint = Paint().apply {
    color = stroke.color
    alpha = (stroke.alpha.coerceIn(0f, 1f) * 255f).toInt()
    strokeWidth = stroke.width.coerceAtLeast(1f)
    style = Paint.Style.STROKE
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
    isAntiAlias = true
}

private fun drawStrokes(canvas: Canvas, strokes: List<InkStroke>) {
    for (stroke in strokes) {
        if (stroke.points.isEmpty()) continue
        val path = Path()
        path.moveTo(stroke.points[0].first, stroke.points[0].second)
        for (i in 1 until stroke.points.size) {
            path.lineTo(stroke.points[i].first, stroke.points[i].second)
        }
        canvas.drawPath(path, paintFor(stroke))
    }
}

/**
 * Dessine les tracés sur un bitmap blanc et enregistre un PNG dans Téléchargements/Orhun.
 * Retourne le dossier (affiché dans le message) ou null en cas d'échec.
 */
private fun saveStrokesPng(context: Context, strokes: List<InkStroke>): String? {
    val width = 800
    val height = 400
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)
    drawStrokes(canvas, strokes)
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

/**
 * Dessine les tracés dans un PDF (une page blanche 800 × 400) et l'enregistre dans
 * Téléchargements/Orhun. Retourne le dossier ou null en cas d'échec.
 */
private fun saveStrokesPdf(context: Context, strokes: List<InkStroke>): String? {
    val width = 800
    val height = 400
    val document = PdfDocument()
    try {
        val pageInfo = PdfDocument.PageInfo.Builder(width, height, 1).create()
        val page = document.startPage(pageInfo)
        page.canvas.drawColor(Color.WHITE)
        drawStrokes(page.canvas, strokes)
        document.finishPage(page)

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "orhun_ecriture_${System.currentTimeMillis()}.pdf")
            put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/Orhun")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        try {
            val stream = resolver.openOutputStream(uri) ?: return null
            stream.use { out -> document.writeTo(out) }
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            return null
        }
        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return "Téléchargements/Orhun"
    } catch (e: Exception) {
        return null
    } finally {
        runCatching { document.close() }
    }
}
