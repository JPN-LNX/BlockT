package com.jpnlnx.ct.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.jpnlnx.ct.core.PhaseType
import com.jpnlnx.ct.core.WorkoutFormat

/**
 * Phases lisibles sans les couleurs (daltonisme, plein soleil) : chaque famille de phase a sa forme, dessinée à côté
 * du nom de la phase, et le bandeau des transitions est rayé.
 */
enum class PhaseShape { EFFORT, TRANSITION, PAUSE, COOLDOWN }

fun phaseShape(type: PhaseType?): PhaseShape = when (type) {
    PhaseType.EFFORT, PhaseType.WARMUP, PhaseType.AMRAP, PhaseType.FOR_TIME -> PhaseShape.EFFORT
    PhaseType.TRANSITION, PhaseType.GET_READY -> PhaseShape.TRANSITION
    PhaseType.PAUSE, PhaseType.REST, null -> PhaseShape.PAUSE
    PhaseType.COOLDOWN -> PhaseShape.COOLDOWN
}

/** Forme de la phase : éclair (effort), double flèche (transition), deux barres (pause, repos), vague (retour au calme). */
@Composable
fun PhaseIcon(type: PhaseType?, tint: Color, modifier: Modifier = Modifier, description: String? = null) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val shape = phaseShape(type)
    Canvas(if (description != null) modifier.semantics { contentDescription = description } else modifier) {
        val w = size.width
        val h = size.height
        when (shape) {
            PhaseShape.EFFORT -> drawPath(Path().apply {
                moveTo(w * 0.58f, 0f)
                lineTo(w * 0.14f, h * 0.58f)
                lineTo(w * 0.46f, h * 0.58f)
                lineTo(w * 0.36f, h)
                lineTo(w * 0.86f, h * 0.38f)
                lineTo(w * 0.53f, h * 0.38f)
                close()
            }, tint)
            PhaseShape.TRANSITION -> scale(if (rtl) -1f else 1f, 1f) {
                val stroke = Stroke(width = w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                for (x in listOf(0.18f, 0.5f)) drawPath(Path().apply {
                    moveTo(w * x, h * 0.2f)
                    lineTo(w * (x + 0.3f), h * 0.5f)
                    lineTo(w * x, h * 0.8f)
                }, tint, style = stroke)
            }
            PhaseShape.PAUSE -> for (x in listOf(0.22f, 0.6f)) {
                drawRoundRect(tint, Offset(w * x, h * 0.15f), Size(w * 0.18f, h * 0.7f), CornerRadius(w * 0.05f))
            }
            PhaseShape.COOLDOWN -> {
                val stroke = Stroke(width = w * 0.11f, cap = StrokeCap.Round)
                for (y in listOf(0.35f, 0.65f)) drawPath(Path().apply {
                    moveTo(w * 0.1f, h * y)
                    quadraticTo(w * 0.3f, h * (y - 0.18f), w * 0.5f, h * y)
                    quadraticTo(w * 0.7f, h * (y + 0.18f), w * 0.9f, h * y)
                }, tint, style = stroke)
            }
        }
    }
}

/** Rayures discrètes sur le bandeau des transitions, pour les distinguer de l'effort sans la couleur. */
fun Modifier.phaseMotif(type: PhaseType?): Modifier =
    if (phaseShape(type) != PhaseShape.TRANSITION) this else drawBehind {
        val step = 18.dp.toPx()
        val stroke = 5.dp.toPx()
        var x = -size.height
        while (x < size.width) {
            drawLine(Color.White.copy(alpha = 0.14f), Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = stroke)
            x += step
        }
    }

/** Couleur de chaque format dans le calendrier du Suivi (texte blanc dessus), Movement Pattern à part. */
fun formatColor(format: WorkoutFormat, movementPattern: Boolean): Color = if (movementPattern) Color(0xFF0B7285) else when (format) {
    WorkoutFormat.CIRCUIT -> Color(0xFF2D6BFF)
    WorkoutFormat.TABATA -> Color(0xFFC2255C)
    WorkoutFormat.EMOM -> Color(0xFF7048E8)
    WorkoutFormat.AMRAP -> Color(0xFFD9480F)
    WorkoutFormat.PYRAMID -> Color(0xFF8D5A2B)
    WorkoutFormat.HIIT -> Color(0xFFC92A2A)
    WorkoutFormat.MOBILITY -> Color(0xFF2B8A3E)
    WorkoutFormat.FOR_TIME -> Color(0xFF495057)
    WorkoutFormat.ENDURANCE -> Color(0xFF9C6B00)
}
