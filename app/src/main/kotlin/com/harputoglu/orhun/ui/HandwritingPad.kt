package com.harputoglu.orhun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.harputoglu.orhun.R
import com.harputoglu.orhun.util.HandwritingRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Fenêtre d'écriture manuscrite : écrire un caractère au doigt, l'application le
 * reconnaît hors ligne (chiffres et lettres majuscules) et propose des suggestions.
 */
@Composable
fun HandwritingDialog(
    onCharacter: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val strokes = remember { mutableStateListOf<List<Pair<Float, Float>>>() }
    var current by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var candidates by remember { mutableStateOf<List<String>>(emptyList()) }
    var noMatch by remember { mutableStateOf(false) }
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
                            val path = Path().apply {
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
            if (candidates.isNotEmpty()) {
                TextButton(onClick = { onCharacter(candidates.first()); clear() }) {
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
