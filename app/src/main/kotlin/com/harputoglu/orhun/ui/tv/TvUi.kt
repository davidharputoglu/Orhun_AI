package com.harputoglu.orhun.ui.tv

import androidx.compose.foundation.Indication
import androidx.compose.foundation.IndicationInstance
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material.ripple.RippleTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Vrai quand l'application tourne sur Android TV. */
val LocalTvMode = staticCompositionLocalOf { false }

/** Couleur de focus TV, choisie pour contraster avec le bleu principal et les surfaces sombres. */
val TvFocusColor = Color(0xFFFFC107)

/** Contour de focus pour les curseurs, qui n'utilisent pas l'indication. */
@Composable
private fun Modifier.tvFocusHighlight(): Modifier {
    if (!LocalTvMode.current) return this
    var focused by remember { mutableStateOf(false) }
    val color = TvFocusColor
    return this
        .onFocusChanged { focused = it.isFocused }
        .then(
            if (focused) {
                Modifier.border(3.dp, color, RoundedCornerShape(10.dp))
            } else {
                Modifier
            }
        )
}

/** Curseur actuellement sélectionné : ses flèches gauche/droite ajustent sa valeur. */
private object TvDpadState {
    var focusedSlider: Any? = null
    var focusedScroll: ((Key) -> Boolean)? = null
}

/**
 * Navigation D-pad TV au niveau de l'écran : déplace le focus avec les quatre flèches.
 * Les champs de texte Compose consomment les flèches même hors saisie ; ce gestionnaire
 * placé au-dessus d'eux permet de sortir d'un champ à la télécommande. Les curseurs
 * horizontalement sélectionnés gardent la main sur gauche/droite.
 */
@Composable
fun Modifier.tvDpadKeys(): Modifier {
    if (!LocalTvMode.current) return this
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    return this.onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        if (event.key == Key.DirectionCenter) {
            // Ouvre le clavier TV sur le champ déjà sélectionné ; sans champ actif, show()
            // ne fait rien et l'événement continue vers le bouton.
            keyboard?.show()
            return@onPreviewKeyEvent false
        }
        val direction = when (event.key) {
            Key.DirectionUp -> FocusDirection.Up
            Key.DirectionDown -> FocusDirection.Down
            Key.DirectionLeft -> FocusDirection.Left
            Key.DirectionRight -> FocusDirection.Right
            else -> return@onPreviewKeyEvent false
        }
        val horizontal = direction == FocusDirection.Left || direction == FocusDirection.Right
        if (horizontal && TvDpadState.focusedSlider != null) return@onPreviewKeyEvent false
        // Zone défilante focalisée (historique TV) : haut/bas fait défiler son contenu.
        if (!horizontal && TvDpadState.focusedScroll?.invoke(event.key) == true) {
            return@onPreviewKeyEvent true
        }
        focusManager.moveFocus(direction)
        // Compose ouvre le clavier dès qu'un champ prend le focus ; sur TV on garde
        // seulement le focus et on ouvre le clavier avec OK.
        keyboard?.hide()
        true
    }
}

/**
 * Rend une zone défilante pilotable avec haut/bas quand elle a le focus (historique
 * de conversation TV). En bout de liste, la flèche n'est pas consommée : le focus
 * sort vers l'élément suivant.
 */
@Composable
fun Modifier.tvDpadScroll(scrollState: ScrollState, stepPx: Int): Modifier {
    if (!LocalTvMode.current) return this
    val scope = rememberCoroutineScope()
    val handler: (Key) -> Boolean = remember(scrollState, stepPx) {
        { key ->
            when (key) {
                Key.DirectionDown -> if (scrollState.value < scrollState.maxValue) {
                    scope.launch {
                        scrollState.scrollTo(
                            (scrollState.value + stepPx).coerceAtMost(scrollState.maxValue)
                        )
                    }
                    true
                } else false
                Key.DirectionUp -> if (scrollState.value > 0) {
                    scope.launch {
                        scrollState.scrollTo(
                            (scrollState.value - stepPx).coerceAtLeast(0)
                        )
                    }
                    true
                } else false
                else -> false
            }
        }
    }
    DisposableEffect(scrollState, handler) {
        onDispose {
            if (TvDpadState.focusedScroll === handler) TvDpadState.focusedScroll = null
        }
    }
    return this.onFocusChanged { state ->
        if (state.isFocused) {
            TvDpadState.focusedScroll = handler
        } else if (TvDpadState.focusedScroll === handler) {
            TvDpadState.focusedScroll = null
        }
    }
}

/**
 * Rend un curseur pilotable aux flèches gauche/droite de la télécommande.
 * Material 3 1.2 ne traite pas les touches du D-pad sur Slider. Haut/bas reste
 * disponible pour quitter le curseur.
 */
@Composable
fun Modifier.tvSliderKeys(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit
): Modifier {
    if (!LocalTvMode.current) return this
    val sliderId = remember { Any() }
    DisposableEffect(sliderId) {
        onDispose {
            if (TvDpadState.focusedSlider === sliderId) TvDpadState.focusedSlider = null
        }
    }
    return this
        .tvFocusHighlight()
        .onFocusChanged { state ->
            if (state.isFocused) {
                TvDpadState.focusedSlider = sliderId
            } else if (TvDpadState.focusedSlider === sliderId) {
                TvDpadState.focusedSlider = null
            }
        }
        .onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val direction = when (event.key) {
                Key.DirectionLeft -> -1
                Key.DirectionRight -> 1
                else -> 0
            }
            if (direction == 0) return@onPreviewKeyEvent false
            val span = valueRange.endInclusive - valueRange.start
            val step = if (steps > 0) span / (steps + 1) else span / 20f
            onValueChange((value + direction * step).coerceIn(valueRange.start, valueRange.endInclusive))
            true
        }
}

/**
 * Ripple Material 3 en mode TV : la couche de focus devient un voile couleur primaire
 * nettement visible sur les boutons, onglets, interrupteurs et cartes cliquables.
 */
object TvRippleTheme : RippleTheme {
    @Composable
    override fun defaultColor(): Color = TvFocusColor

    @Composable
    override fun rippleAlpha(): RippleAlpha = RippleAlpha(
        draggedAlpha = 0.22f,
        focusedAlpha = 0.35f,
        hoveredAlpha = 0.16f,
        pressedAlpha = 0.28f
    )
}

/**
 * Indication de focus pour Android TV : halo et contour visibles sur tous les
 * boutons, cartes, onglets et champs sélectionnables à la télécommande.
 */
@Suppress("DEPRECATION")
object TvFocusIndication : Indication {
    @Composable
    override fun rememberUpdatedInstance(interactionSource: InteractionSource): IndicationInstance {
        val focused by interactionSource.collectIsFocusedAsState()
        val pressed by interactionSource.collectIsPressedAsState()
        val color = TvFocusColor
        return remember(focused, pressed, color) {
            object : IndicationInstance {
                override fun ContentDrawScope.drawIndication() {
                    drawContent()
                    if (focused || pressed) {
                        val stroke = 3.dp.toPx()
                        val radius = CornerRadius(10.dp.toPx(), 10.dp.toPx())
                        drawRoundRect(
                            color = color.copy(alpha = if (pressed) 0.22f else 0.12f),
                            cornerRadius = radius
                        )
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(stroke / 2f, stroke / 2f),
                            size = Size(
                                (this.size.width - stroke).coerceAtLeast(0f),
                                (this.size.height - stroke).coerceAtLeast(0f)
                            ),
                            cornerRadius = radius,
                            style = Stroke(width = stroke)
                        )
                    }
                }
            }
        }
    }
}
