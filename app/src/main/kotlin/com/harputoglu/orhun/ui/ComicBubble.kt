package com.harputoglu.orhun.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Côté où se trouve la pointe de la bulle (comme dans une bande dessinée). */
enum class BubbleTail { NONE, START, END, TOP, BOTTOM }

/**
 * Bulle de dialogue style bande dessinée : coin arrondi, contour encré et petite pointe.
 * - [BubbleTail.START] : pointe à gauche (message d'Orhun, vers son avatar).
 * - [BubbleTail.END] : pointe à droite (message de l'utilisateur).
 * - [BubbleTail.TOP] : pointe en haut, centrée (réponse au-dessus du robot flottant).
 * - [BubbleTail.BOTTOM] : pointe en bas, centrée.
 */
@Composable
fun ComicBubble(
    modifier: Modifier = Modifier,
    fill: Color = MaterialTheme.colorScheme.surface,
    ink: Color = MaterialTheme.colorScheme.onSurface,
    tail: BubbleTail = BubbleTail.NONE,
    corner: Dp = 18.dp,
    animateOnAppear: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    // Apparition douce : la bulle grandit un peu et se montre en ~0,2 s.
    val appear = remember { Animatable(if (animateOnAppear) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (animateOnAppear) {
            appear.animateTo(1f, animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing))
        }
    }
    val origin = when (tail) {
        BubbleTail.START -> TransformOrigin(0f, 0.3f)
        BubbleTail.END -> TransformOrigin(1f, 0.3f)
        BubbleTail.TOP -> TransformOrigin(0.5f, 0f)
        BubbleTail.BOTTOM -> TransformOrigin(0.5f, 1f)
        BubbleTail.NONE -> TransformOrigin(0.5f, 0.5f)
    }
    val tailW = 12.dp
    val tailH = 14.dp
    val padStart = if (tail == BubbleTail.START) tailW else 0.dp
    val padEnd = if (tail == BubbleTail.END) tailW else 0.dp
    val padTop = if (tail == BubbleTail.TOP) tailH else 0.dp
    val padBottom = if (tail == BubbleTail.BOTTOM) tailH else 0.dp

    Box(
        modifier = modifier
            .graphicsLayer {
                val p = appear.value
                alpha = p
                val s = 0.84f + 0.16f * p
                scaleX = s
                scaleY = s
                transformOrigin = origin
            }
            .drawBehind {
            val w = size.width
            val h = size.height
            val tw = 12.dp.toPx()
            val th = 14.dp.toPx()
            val radius = corner.toPx()
            val stroke = 1.5.dp.toPx()

            val left = if (tail == BubbleTail.START) tw else 0f
            val right = if (tail == BubbleTail.END) w - tw else w
            val top = if (tail == BubbleTail.TOP) th else 0f
            val bottom = if (tail == BubbleTail.BOTTOM) h - th else h

            val bubble = Path().apply {
                addRoundRect(RoundRect(Rect(left, top, right, bottom), CornerRadius(radius, radius)))
            }
            // Ombre légère sous la bulle.
            drawPath(bubble, Color.Black.copy(alpha = 0.12f), style = Stroke(width = stroke * 2.2f))
            drawPath(bubble, fill)
            drawPath(bubble, ink, style = Stroke(width = stroke))

            if (tail != BubbleTail.NONE) {
                val base1: Offset
                val base2: Offset
                val tip: Offset
                when (tail) {
                    BubbleTail.START -> {
                        val cy = top + th + 10.dp.toPx()
                        base1 = Offset(left + stroke, cy - th / 2)
                        base2 = Offset(left + stroke, cy + th / 2)
                        tip = Offset(0f, cy)
                    }
                    BubbleTail.END -> {
                        val cy = top + th + 10.dp.toPx()
                        base1 = Offset(right - stroke, cy - th / 2)
                        base2 = Offset(right - stroke, cy + th / 2)
                        tip = Offset(w, cy)
                    }
                    BubbleTail.TOP -> {
                        val cx = w / 2f
                        val half = 11.dp.toPx()
                        base1 = Offset(cx - half, top + stroke)
                        base2 = Offset(cx + half, top + stroke)
                        tip = Offset(cx, 0f)
                    }
                    BubbleTail.BOTTOM -> {
                        val cx = w / 2f
                        val half = 11.dp.toPx()
                        base1 = Offset(cx - half, bottom - stroke)
                        base2 = Offset(cx + half, bottom - stroke)
                        tip = Offset(cx, h)
                    }
                    BubbleTail.NONE -> return@drawBehind
                }
                val tri = Path().apply {
                    moveTo(base1.x, base1.y)
                    lineTo(tip.x, tip.y)
                    lineTo(base2.x, base2.y)
                    close()
                }
                // Le remplissage efface le contour de la bulle à la base de la pointe.
                drawPath(tri, fill)
                val edge = Path().apply {
                    moveTo(base1.x, base1.y)
                    lineTo(tip.x, tip.y)
                    lineTo(base2.x, base2.y)
                }
                drawPath(
                    edge,
                    ink,
                    style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    ) {
        Column(
            modifier = Modifier.padding(
                start = padStart + 12.dp,
                end = padEnd + 12.dp,
                top = padTop + 8.dp,
                bottom = padBottom + 8.dp
            ),
            content = content
        )
    }
}
