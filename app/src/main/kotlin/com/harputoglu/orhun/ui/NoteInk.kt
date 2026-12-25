package com.harputoglu.orhun.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.util.StorageManager
import java.io.File
import java.util.Locale

/** Un trait de dessin de note : points normalisés 0..1, couleur ARGB, épaisseur relative à la largeur. */
data class NoteInkStroke(
    val points: List<Pair<Float, Float>>,
    val color: Int,
    val width: Float,
    val erase: Boolean = false
)

/** Dessin d'une page : traits et proportion largeur/hauteur de la zone de dessin de l'écran. */
data class NoteInkDrawing(
    val strokes: List<NoteInkStroke>,
    val aspectRatio: Float = NOTE_INK_LEGACY_ASPECT
)

/** Proportion utilisée pour les anciens fichiers de dessin (sans en-tête de proportion). */
const val NOTE_INK_LEGACY_ASPECT = 1f / 0.66f
private const val INK_ASPECT_PREFIX = "#aspect="
private const val INK_SCALE = 10000f
private const val PEN_WIDTH = 0.012f
private const val ERASER_WIDTH = 0.055f

/** Palette d'encres du carnet. */
private val INK_COLORS = listOf(
    0xFF3B2A18.toInt() to R.string.notes2_ink_color_brown,
    0xFF1A1A1A.toInt() to R.string.notes2_ink_color_black,
    0xFF1E4E8C.toInt() to R.string.notes2_ink_color_blue,
    0xFFA3291F.toInt() to R.string.notes2_ink_color_red,
    0xFF2E6B3E.toInt() to R.string.notes2_ink_color_green,
    0xFFB7791F.toInt() to R.string.notes2_ink_color_amber
)

/** Encode les traits d'une page en texte (en-tête de proportion optionnel, puis un trait par ligne). */
fun encodeNoteInk(strokes: List<NoteInkStroke>, aspectRatio: Float? = null): String = buildString {
    if (aspectRatio != null && aspectRatio.isFinite() && aspectRatio > 0f) {
        append(INK_ASPECT_PREFIX).append(String.format(Locale.US, "%.5f", aspectRatio)).append('\n')
    }
    strokes.forEach { s ->
        if (s.points.isEmpty()) return@forEach
        append(Integer.toHexString(s.color))
        append(';').append((s.width * INK_SCALE).toInt().coerceAtLeast(1))
        append(';').append(if (s.erase) 1 else 0)
        s.points.forEach { (x, y) ->
            append(';')
                .append((x.coerceIn(0f, 1f) * INK_SCALE).toInt())
                .append(',')
                .append((y.coerceIn(0f, 1f) * INK_SCALE).toInt())
        }
        append('\n')
    }
}

/** Relit les traits encodés par [encodeNoteInk]. */
fun decodeNoteInk(text: String): List<NoteInkStroke> =
    text.lineSequence().filterNot { it.startsWith("#") }.mapNotNull { line ->
        val parts = line.split(';')
        if (parts.size < 4) return@mapNotNull null
        val color = parts[0].toLongOrNull(16)?.toInt() ?: return@mapNotNull null
        val width = (parts[1].toIntOrNull() ?: 0) / INK_SCALE
        val erase = parts[2] == "1"
        val points = parts.drop(3).mapNotNull { p ->
            val xy = p.split(',')
            val x = xy.getOrNull(0)?.toFloatOrNull() ?: return@mapNotNull null
            val y = xy.getOrNull(1)?.toFloatOrNull() ?: return@mapNotNull null
            (x / INK_SCALE).coerceIn(0f, 1f) to (y / INK_SCALE).coerceIn(0f, 1f)
        }
        if (points.isEmpty()) null else NoteInkStroke(points, color, width.coerceAtLeast(0.001f), erase)
    }.toList()

/** Relit la proportion largeur/hauteur enregistrée, ou la valeur des anciens fichiers. */
fun decodeNoteInkAspect(text: String): Float =
    text.lineSequence()
        .firstOrNull { it.startsWith(INK_ASPECT_PREFIX) }
        ?.removePrefix(INK_ASPECT_PREFIX)?.trim()?.toFloatOrNull()
        ?.takeIf { it.isFinite() && it > 0f }
        ?: NOTE_INK_LEGACY_ASPECT

/** Relit un fichier de dessin complet : traits et proportion de la zone de dessin. */
fun decodeNoteInkDrawing(text: String): NoteInkDrawing =
    NoteInkDrawing(decodeNoteInk(text), decodeNoteInkAspect(text))

/** Relie les numéros de page aux fichiers de dessin (« page|fichier » par ligne). */
fun parseInkMap(raw: String): Map<Int, String> =
    raw.lineSequence().mapNotNull { line ->
        val idx = line.indexOf('|')
        if (idx <= 0) return@mapNotNull null
        val page = line.substring(0, idx).toIntOrNull() ?: return@mapNotNull null
        val name = line.substring(idx + 1).trim()
        if (name.isEmpty()) null else page to name
    }.toMap()

fun formatInkMap(map: Map<Int, String>): String =
    map.entries.sortedBy { it.key }.joinToString("\n") { "${it.key}|${it.value}" }

/** Charge les dessins de chaque page d'une note depuis le dossier privé `note_ink`. */
fun loadNoteInk(context: Context, inkPaths: String): Map<Int, NoteInkDrawing> {
    val result = mutableMapOf<Int, NoteInkDrawing>()
    val dir = runCatching { StorageManager.noteInkDir(context.applicationContext) }.getOrNull() ?: return result
    parseInkMap(inkPaths).forEach { (page, name) ->
        runCatching {
            val file = File(dir, name)
            if (file.exists()) result[page] = decodeNoteInkDrawing(file.readText())
        }
    }
    return result
}

/** Supprime les fichiers de dessin d'une note (corbeille définitive ou suppression de profil). */
fun deleteNoteInkFiles(context: Context, inkPaths: String) {
    val dir = runCatching { StorageManager.noteInkDir(context.applicationContext) }
        .getOrElse { File(context.filesDir, StorageManager.NOTE_INK_KIND) }
    parseInkMap(inkPaths).values.forEach { name ->
        runCatching {
            val file = File(dir, name)
            val allowed = file.canonicalPath.startsWith(dir.canonicalPath) ||
                file.canonicalPath.startsWith(context.filesDir.canonicalPath)
            if (file.exists() && allowed) file.delete()
        }
    }
}

/**
 * Zone d'écriture au doigt et de dessin d'une page de note.
 * Le doigt trace l'encre choisie ou la gomme ; les traits sont gardés en mémoire puis
 * enregistrés avec la note dans le dossier privé `note_ink`.
 */
@Composable
fun NoteInkArea(
    pageKey: Int,
    pageStrokes: List<NoteInkStroke>,
    onStrokesChange: (List<NoteInkStroke>) -> Unit,
    drawMode: Boolean,
    onDrawModeChange: (Boolean) -> Unit,
    onAspectChange: (Float) -> Unit = {}
) {
    var penColor by remember { mutableIntStateOf(INK_COLORS[0].first) }
    var eraser by remember { mutableStateOf(false) }
    var current by remember(pageKey) { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    val strokesNow = rememberUpdatedState(pageStrokes)
    val changeNow = rememberUpdatedState(onStrokesChange)
    val aspectNow = rememberUpdatedState(onAspectChange)
    var canvasWidth by remember { mutableIntStateOf(0) }
    var canvasHeight by remember { mutableIntStateOf(0) }

    LaunchedEffect(pageKey, drawMode) {
        current = emptyList()
    }
    // La zone garde la même taille quand on change de page : on redonne la proportion à chaque page.
    LaunchedEffect(pageKey, canvasWidth, canvasHeight) {
        if (canvasWidth > 0 && canvasHeight > 0) {
            aspectNow.value(canvasWidth.toFloat() / canvasHeight.toFloat())
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.notes2_ink_title),
            style = MaterialTheme.typography.labelLarge
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (drawMode) {
                FilledTonalButton(onClick = { onDrawModeChange(false) }) {
                    Text(stringResource(R.string.notes2_ink_disable))
                }
            } else {
                OutlinedButton(onClick = { onDrawModeChange(true) }) {
                    Text(stringResource(R.string.notes2_ink_enable))
                }
            }
            INK_COLORS.forEach { (color, labelRes) ->
                val label = stringResource(labelRes)
                val selected = penColor == color && !eraser
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(color))
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.tertiary else Color(0xFFB99A6B),
                            shape = CircleShape
                        )
                        .semantics { contentDescription = label }
                        .clickable {
                            penColor = color
                            eraser = false
                        }
                )
            }
            if (eraser) {
                FilledTonalButton(onClick = { eraser = true }) {
                    Text(stringResource(R.string.notes2_ink_eraser))
                }
            } else {
                OutlinedButton(onClick = { eraser = true }) {
                    Text(stringResource(R.string.notes2_ink_eraser))
                }
            }
            OutlinedButton(
                onClick = { onStrokesChange(pageStrokes.dropLast(1)) },
                enabled = pageStrokes.isNotEmpty()
            ) {
                Text(stringResource(R.string.notes2_ink_undo))
            }
            OutlinedButton(
                onClick = { onStrokesChange(emptyList()) },
                enabled = pageStrokes.isNotEmpty()
            ) {
                Text(stringResource(R.string.notes2_ink_clear))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp)
                .onSizeChanged { size ->
                    canvasWidth = size.width
                    canvasHeight = size.height
                }
                .clip(RoundedCornerShape(12.dp))
                .drawBehind {
                    drawRect(Color(0xFFFBF3E2))
                    val step = 34.dp.toPx()
                    var y = 56.dp.toPx()
                    while (y < size.height) {
                        drawLine(
                            color = Color(0xFFB99A6B).copy(alpha = 0.22f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                        y += step
                    }
                    drawRect(color = Color(0xFFB99A6B), style = Stroke(width = 2.dp.toPx()))
                }
                .then(
                    if (drawMode) {
                        Modifier.pointerInput(eraser, penColor, pageKey) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val w = size.width.coerceAtLeast(1)
                                val h = size.height.coerceAtLeast(1)
                                fun norm(pos: Offset): Pair<Float, Float> =
                                    (pos.x / w).coerceIn(0f, 1f) to (pos.y / h).coerceIn(0f, 1f)
                                current = listOf(norm(down.position))
                                var active = true
                                while (active) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null) {
                                        active = false
                                    } else if (change.pressed) {
                                        val p = norm(change.position)
                                        val last = current.lastOrNull()
                                        if (last == null ||
                                            kotlin.math.abs((p.first - last.first) * w) >= 2.5f ||
                                            kotlin.math.abs((p.second - last.second) * h) >= 2.5f
                                        ) {
                                            if (current.size < 3000) current = current + p
                                        }
                                        change.consume()
                                    } else {
                                        active = false
                                    }
                                }
                                val done = current
                                current = emptyList()
                                if (done.isNotEmpty()) {
                                    val stroke = if (eraser) {
                                        NoteInkStroke(done, 0, ERASER_WIDTH, erase = true)
                                    } else {
                                        NoteInkStroke(done, penColor, PEN_WIDTH, erase = false)
                                    }
                                    changeNow.value(strokesNow.value + stroke)
                                }
                            }
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            if (!drawMode && pageStrokes.isEmpty()) {
                Text(
                    text = stringResource(R.string.notes2_ink_hint),
                    color = Color(0xFF6E5438),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            ) {
                fun drawStroke(s: NoteInkStroke) {
                    if (s.points.isEmpty()) return
                    val blend = if (s.erase) BlendMode.Clear else BlendMode.SrcOver
                    if (s.points.size == 1) {
                        drawCircle(
                            color = Color(s.color),
                            radius = (s.width * size.width) / 2f,
                            center = Offset(
                                s.points[0].first * size.width,
                                s.points[0].second * size.height
                            ),
                            blendMode = blend
                        )
                        return
                    }
                    val path = Path().apply {
                        moveTo(s.points[0].first * size.width, s.points[0].second * size.height)
                        for (i in 1 until s.points.size) {
                            lineTo(s.points[i].first * size.width, s.points[i].second * size.height)
                        }
                    }
                    drawPath(
                        path = path,
                        color = Color(s.color),
                        style = Stroke(
                            width = s.width * size.width,
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        ),
                        blendMode = blend
                    )
                }
                pageStrokes.forEach { drawStroke(it) }
                if (current.isNotEmpty()) {
                    drawStroke(
                        if (eraser) NoteInkStroke(current, 0, ERASER_WIDTH, erase = true)
                        else NoteInkStroke(current, penColor, PEN_WIDTH, erase = false)
                    )
                }
            }
        }
    }
}
