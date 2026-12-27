package com.jpnlnx.ct.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

/**
 * Anneau de progression : la piste en gris, l'arc coloré qui part du haut et tourne dans le sens des aiguilles
 * d'une montre. Le contenu (chrono, durée) est centré dedans.
 */
@Composable
fun ProgressRing(
    progress: Float,
    color: Color,
    trackColor: Color,
    size: Dp,
    modifier: Modifier = Modifier,
    stroke: Dp = 16.dp,
    content: @Composable BoxScope.() -> Unit,
) = ProgressRing({ progress }, color, trackColor, size, modifier, stroke, content)

/** Même anneau, l'avancement lu au moment du dessin : une animation ne redessine que l'arc, sans recomposer. */
@Composable
fun ProgressRing(
    progress: () -> Float,
    color: Color,
    trackColor: Color,
    size: Dp,
    modifier: Modifier = Modifier,
    stroke: Dp = 16.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val inset = w / 2
            val arcSize = Size(this.size.width - w, this.size.height - w)
            drawArc(trackColor, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(w))
            val p = progress().coerceIn(0f, 1f)
            if (p > 0f) drawArc(color, -90f, 360f * p, false, Offset(inset, inset), arcSize, style = Stroke(w, cap = StrokeCap.Round))
        }
        content()
    }
}

/**
 * Avancement lissé : le chrono avance par pas de 100 ms, l'anneau glisse d'un pas au suivant à chaque image.
 * Un grand saut (nouvelle phase, Revenir, Passer) est pris tel quel, sans animation.
 */
@Composable
fun rememberSmoothProgress(target: Float): () -> Float {
    val anim = remember { Animatable(target) }
    LaunchedEffect(target) {
        if (abs(target - anim.value) > 0.2f) anim.snapTo(target)
        else anim.animateTo(target, tween(durationMillis = SMOOTH_MS, easing = LinearEasing))
    }
    return { anim.value }
}

/** Un peu plus long que le pas du chrono (100 ms) : l'arc ne s'arrête jamais entre deux pas. */
private const val SMOOTH_MS = 120

/**
 * Anneau de réglage d'une valeur (durée de la séance) : on glisse le doigt autour, ou on touche un point de l'anneau.
 * Un tour complet vaut [max] ; la valeur est arrondie au pas et bornée à [min]..[max].
 * Lecteur d'écran : réglable comme un curseur (balayage haut / bas).
 */
@Composable
fun DialRing(
    value: Int,
    min: Int,
    max: Int,
    step: Int,
    color: Color,
    trackColor: Color,
    size: Dp,
    description: String,
    valueText: String,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val current by rememberUpdatedState(value)
    val onValue by rememberUpdatedState(onChange)
    fun pick(pos: Offset, box: IntSize, dragging: Boolean) {
        val dx = pos.x - box.width / 2f
        val dy = pos.y - box.height / 2f
        // Angle depuis le haut, dans le sens des aiguilles d'une montre, de 0 à 1.
        var turn = (atan2(dx, -dy) / (2 * PI)).toFloat()
        if (turn < 0) turn += 1f
        // En glissant, sans saut de 120 à 10 en passant par le haut : on reste à la borne la plus proche de la valeur actuelle.
        val raw = turn * max
        val snapped = ((raw / step).roundToInt() * step).coerceIn(min, max)
        val jump = dragging && kotlin.math.abs(snapped - current) > max / 2
        val v = if (jump) (if (current > max / 2) max else min) else snapped
        if (v != current) onValue(v)
    }
    ProgressRing(
        progress = value / max.toFloat(),
        color = color,
        trackColor = trackColor,
        size = size,
        modifier = modifier
            .pointerInput(min, max, step) {
                detectTapGestures { pick(it, this.size, dragging = false) }
            }
            .pointerInput(min, max, step) {
                detectDragGestures { change, _ -> change.consume(); pick(change.position, this.size, dragging = true) }
            }
            .semantics {
                contentDescription = description
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), min.toFloat()..max.toFloat(), (max - min) / step - 1)
                setProgress { target ->
                    val v = ((target / step).roundToInt() * step).coerceIn(min, max)
                    if (v != current) onValue(v)
                    true
                }
            },
        content = content,
    )
}
