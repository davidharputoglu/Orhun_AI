package com.harputoglu.orhun.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.content.res.ResourcesCompat
import com.harputoglu.orhun.R
import com.harputoglu.orhun.util.OrkhonRunes
import kotlin.math.cos
import kotlin.math.sin

/**
 * Anneau de runes Orkhon qui tourne autour d'un centre, inspiré de l'application Tamga.
 * Sert d'avatar et d'indicateur « l'IA réfléchit ». Plus rapide quand [thinking] est vrai.
 */
@Composable
fun RuneRing(
    modifier: Modifier = Modifier,
    thinking: Boolean = false,
    contentDescription: String? = null,
    showBackground: Boolean = true
) {
    val context = LocalContext.current
    val typeface = remember(context) {
        runCatching { ResourcesCompat.getFont(context, R.font.noto_sans_old_turkic) }.getOrNull()
    }
    val runeColor = MaterialTheme.colorScheme.primary
    val bgColor = MaterialTheme.colorScheme.surfaceVariant
    val runes = remember {
        listOf(0x10C00, 0x10C02, 0x10C03, 0x10C06, 0x10C09, 0x10C0D, 0x10C14, 0x10C16)
            .map { OrkhonRunes.rune(it) }
    }
    val transition = rememberInfiniteTransition(label = "rune-ring")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (thinking) 1300 else 7000,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "rune-angle"
    )
    val desc = contentDescription
    Box(
        modifier = modifier
            .clip(CircleShape)
            .then(if (showBackground) Modifier.background(bgColor) else Modifier)
            .then(
                if (desc != null) Modifier.semantics { this.contentDescription = desc }
                else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val side = minOf(size.width, size.height)
            if (side <= 0f) return@Canvas
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = side * 0.32f
            val stroke = (side * 0.035f).coerceAtLeast(1f)
            drawCircle(
                color = runeColor.copy(alpha = 0.35f),
                radius = radius,
                center = center,
                style = Stroke(width = stroke)
            )
            val paint = android.graphics.Paint().apply {
                isAntiAlias = true
                color = runeColor.toArgb()
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = side * 0.23f
                typeface?.let { this.typeface = it }
            }
            val native = drawContext.canvas.nativeCanvas
            for (index in runes.indices) {
                val radians = Math.toRadians((angle + index * 360f / runes.size).toDouble())
                val x = center.x + (cos(radians) * radius).toFloat()
                val y = center.y + (sin(radians) * radius).toFloat()
                native.drawText(runes[index], x, y + paint.textSize * 0.35f, paint)
            }
        }
    }
}
