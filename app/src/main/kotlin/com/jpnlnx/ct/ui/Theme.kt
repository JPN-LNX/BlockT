package com.jpnlnx.ct.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jpnlnx.ct.R
import com.jpnlnx.ct.core.Category
import com.jpnlnx.ct.core.CircuitMode
import com.jpnlnx.ct.core.Equipment
import com.jpnlnx.ct.core.Pattern
import com.jpnlnx.ct.core.Phase
import com.jpnlnx.ct.core.PhaseType
import com.jpnlnx.ct.core.WorkoutFormat
import com.jpnlnx.ct.core.Zone
import com.jpnlnx.ct.data.ThemeMode

/**
 * Charte « Plein phare » : bleu roi du voyant de plein phare pour l'accent (bleu pervenche en thème sombre),
 * le bleu nuit de la kettlebell de l'icône en second, fonds blancs. L'icône garde son dégradé vert.
 */
val CtBeam = Color(0xFF3446E0)
val CtBeamLight = Color(0xFF8C9BFF)
val CtNavy = Color(0xFF0F1E4A)
/** Bleu nuit pâle, pour le second accent en thème sombre (le bleu nuit ne se lirait pas sur fond noir). */
val CtNavyLight = Color(0xFFC7D2FE)
/** Bleu nuit éclairci, lisible sur fond clair comme sombre (calendrier). */
val CtBlue = Color(0xFF26386F)

/** Couleurs propres à l'appli, en version claire et sombre. */
data class CtColors(
    val effort: Color,
    val transition: Color,
    val pause: Color,
    val cooldown: Color,
    val soft: Color,
    val muted: Color,
    val hard: Color,
    val danger: Color,
    val dark: Boolean,
)

private val LightCt = CtColors(
    effort = Color(0xFF15803D), transition = Color(0xFFD9480F), pause = Color(0xFF26386F), cooldown = Color(0xFF1C7C8C),
    soft = Color(0xFFF2F4F8), muted = Color(0xFF6B7280), hard = Color(0xFFB42318), danger = Color(0xFFB42318), dark = false,
)

/** Thème sombre : couleurs de phase un peu assombries pour garder le texte blanc lisible sans éblouir. */
private val DarkCt = CtColors(
    effort = Color(0xFF166534), transition = Color(0xFFC2410C), pause = Color(0xFF1E2C57), cooldown = Color(0xFF166470),
    soft = Color(0xFF1D2330), muted = Color(0xFF9AA3B2), hard = Color(0xFFF97066), danger = Color(0xFFF97066), dark = true,
)

val LocalCtColors = staticCompositionLocalOf { LightCt }

val EffortGreen: Color @Composable @ReadOnlyComposable get() = LocalCtColors.current.effort
val TransitionOrange: Color @Composable @ReadOnlyComposable get() = LocalCtColors.current.transition
val PauseSlate: Color @Composable @ReadOnlyComposable get() = LocalCtColors.current.pause
val SoftGrey: Color @Composable @ReadOnlyComposable get() = LocalCtColors.current.soft
val TextMuted: Color @Composable @ReadOnlyComposable get() = LocalCtColors.current.muted
val HardRed: Color @Composable @ReadOnlyComposable get() = LocalCtColors.current.hard
val DangerRed: Color @Composable @ReadOnlyComposable get() = LocalCtColors.current.danger

private val lightColors = lightColorScheme(
    primary = CtBeam,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E4FF),
    onPrimaryContainer = CtNavy,
    secondary = CtNavy,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0E7FF),
    onSecondaryContainer = CtNavy,
    background = Color.White,
    onBackground = Color(0xFF1A1C22),
    surface = Color.White,
    onSurface = Color(0xFF1A1C22),
    surfaceVariant = LightCt.soft,
    onSurfaceVariant = LightCt.muted,
    surfaceContainer = Color.White,
    surfaceContainerLow = LightCt.soft,
    surfaceContainerHigh = LightCt.soft,
    surfaceContainerHighest = Color(0xFFE6E9F0),
    outline = Color(0xFFD5D9E2),
    outlineVariant = Color(0xFFE6E9F0),
)

private val darkColors = darkColorScheme(
    primary = CtBeamLight,
    onPrimary = CtNavy,
    primaryContainer = Color(0xFF1E2560),
    onPrimaryContainer = Color(0xFFE0E4FF),
    secondary = CtNavyLight,
    onSecondary = CtNavy,
    secondaryContainer = Color(0xFF1A2A5C),
    onSecondaryContainer = Color(0xFFE0E7FF),
    background = Color(0xFF0F131B),
    onBackground = Color(0xFFE8EBF2),
    surface = Color(0xFF0F131B),
    onSurface = Color(0xFFE8EBF2),
    surfaceVariant = DarkCt.soft,
    onSurfaceVariant = DarkCt.muted,
    surfaceContainer = Color(0xFF171C26),
    surfaceContainerLow = Color(0xFF171C26),
    surfaceContainerHigh = DarkCt.soft,
    surfaceContainerHighest = Color(0xFF2B3242),
    outline = Color(0xFF3A4254),
    outlineVariant = Color(0xFF2B3242),
)

/** Thème clair ou sombre (ou celui du téléphone), bleu plein phare et bleu nuit, police système (Roboto). */
@Composable
fun CtTheme(mode: ThemeMode = ThemeMode.AUTO, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.AUTO -> isSystemInDarkTheme()
    }
    CompositionLocalProvider(LocalCtColors provides if (dark) DarkCt else LightCt) {
        MaterialTheme(colorScheme = if (dark) darkColors else lightColors, content = content)
    }
}

/** Accent lisible sur le fond : bleu plein phare en thème clair, bleu pervenche en thème sombre. */
val Accent: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary

/** Second accent, le bleu nuit de la kettlebell (bleu nuit pâle en thème sombre) : anneau de la séance. */
val Accent2: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.secondary

@Composable
@ReadOnlyComposable
fun phaseColor(type: PhaseType?): Color {
    val c = LocalCtColors.current
    return when (type) {
        PhaseType.EFFORT, PhaseType.WARMUP, PhaseType.AMRAP, PhaseType.FOR_TIME -> c.effort
        PhaseType.TRANSITION, PhaseType.GET_READY -> c.transition
        PhaseType.PAUSE, PhaseType.REST -> c.pause
        PhaseType.COOLDOWN -> c.cooldown
        null -> c.pause
    }
}

/** Petite étiquette arrondie (matériel, complément, niveau). */
@Composable
fun Tag(text: String, color: Color = TextMuted, background: Color = SoftGrey) {
    Box(
        Modifier
            .background(background, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text, color = color, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

// ── Libellés traduits ──────────────────────────────────────────────────────

fun phaseLabel(context: Context, phase: Phase?): String = context.getString(
    when (phase?.type) {
        PhaseType.GET_READY -> R.string.phase_get_ready
        PhaseType.WARMUP -> R.string.phase_warmup
        PhaseType.EFFORT -> R.string.phase_effort
        PhaseType.TRANSITION -> R.string.phase_transition
        PhaseType.PAUSE -> R.string.phase_pause
        PhaseType.REST -> R.string.phase_rest
        PhaseType.AMRAP -> R.string.phase_amrap
        PhaseType.FOR_TIME -> R.string.phase_for_time
        PhaseType.COOLDOWN -> R.string.phase_cooldown
        null -> R.string.app_name
    }
)

@Composable
fun phaseLabel(phase: Phase?): String = phaseLabel(LocalContext.current, phase)

/** Résultats For Time : « 5:12 · plafond (9) » (temps du bloc, ou étapes faites si le plafond est tombé). */
fun forTimeResults(context: Context, results: List<Int>): String = results.joinToString(" · ") { r ->
    if (r > 0) formatClock(r) else context.getString(R.string.for_time_capped, -r)
}

fun zoneRes(z: Zone) = when (z) {
    Zone.UPPER -> R.string.zone_upper
    Zone.LOWER -> R.string.zone_lower
    Zone.CORE -> R.string.zone_core
    Zone.FULL -> R.string.zone_full
}

fun equipmentRes(e: Equipment) = when (e) {
    Equipment.BODYWEIGHT -> R.string.eq_bodyweight
    Equipment.WEIGHTS -> R.string.eq_weights
    Equipment.PULLUP_BAR -> R.string.eq_bar
    Equipment.STRAPS -> R.string.eq_straps
    Equipment.BAND -> R.string.eq_band
}

fun categoryRes(c: Category) = when (c) {
    Category.BODYWEIGHT -> R.string.eq_bodyweight
    Category.BAR -> R.string.eq_bar
    Category.WEIGHTS -> R.string.eq_weights
    Category.STRAPS -> R.string.eq_straps
    Category.BAND -> R.string.eq_band
    Category.WARMUP -> R.string.cat_warmup
    Category.COOLDOWN -> R.string.cat_cooldown
}

fun formatRes(f: WorkoutFormat) = when (f) {
    WorkoutFormat.CIRCUIT -> R.string.format_circuit
    WorkoutFormat.TABATA -> R.string.format_tabata
    WorkoutFormat.EMOM -> R.string.format_emom
    WorkoutFormat.AMRAP -> R.string.format_amrap
    WorkoutFormat.PYRAMID -> R.string.format_pyramid
    WorkoutFormat.HIIT -> R.string.format_hiit
    WorkoutFormat.MOBILITY -> R.string.format_mobility
    WorkoutFormat.FOR_TIME -> R.string.format_for_time
    WorkoutFormat.ENDURANCE -> R.string.format_endurance
}

fun formatHelpRes(f: WorkoutFormat) = when (f) {
    WorkoutFormat.CIRCUIT -> R.string.format_circuit_help
    WorkoutFormat.TABATA -> R.string.format_tabata_help
    WorkoutFormat.EMOM -> R.string.format_emom_help
    WorkoutFormat.AMRAP -> R.string.format_amrap_help
    WorkoutFormat.PYRAMID -> R.string.format_pyramid_help
    WorkoutFormat.HIIT -> R.string.format_hiit_help
    WorkoutFormat.MOBILITY -> R.string.format_mobility_help
    WorkoutFormat.FOR_TIME -> R.string.format_for_time_help
    WorkoutFormat.ENDURANCE -> R.string.format_endurance_help
}

fun circuitModeRes(m: CircuitMode) = when (m) {
    CircuitMode.PYRAMID -> R.string.mode_pyramid
    CircuitMode.ALTERNATE -> R.string.mode_alternate
    CircuitMode.LIGHT -> R.string.mode_light
}

/** Nom traduit d'un schéma de mouvement (« Poussée horizontale », « Core »), à la place du nom de code (PUSH_H). */
fun patternRes(p: Pattern) = when (p) {
    Pattern.SQUAT -> R.string.pattern_name_squat
    Pattern.HINGE -> R.string.pattern_name_hinge
    Pattern.LUNGE -> R.string.pattern_name_lunge
    Pattern.PUSH_H -> R.string.pattern_name_push_h
    Pattern.PUSH_V -> R.string.pattern_name_push_v
    Pattern.PULL_H -> R.string.pattern_name_pull_h
    Pattern.PULL_V -> R.string.pattern_name_pull_v
    Pattern.HANG -> R.string.pattern_name_hang
    Pattern.CARRY -> R.string.pattern_name_carry
    Pattern.ROTATION -> R.string.pattern_name_core
    Pattern.NONE -> R.string.pattern_none
}

@Composable
fun Pattern.text() = stringResource(patternRes(this))

/** Nom détaillé, dans la fiche d'un exercice : Core avec ce qu'il regroupe. */
@Composable
fun Pattern.detailText() = if (this == Pattern.ROTATION) stringResource(R.string.pattern_name_core_detail) else text()

@Composable
fun Zone.text() = stringResource(zoneRes(this))

@Composable
fun Equipment.text() = stringResource(equipmentRes(this))

@Composable
fun Category.text() = stringResource(categoryRes(this))

@Composable
fun levelLabel(level: Int) = stringResource(if (level >= 3) R.string.level_hard_n else R.string.level_easy_n, level)

/** Durées : « 12 min », « 45 s », « 1 h 05 », « 2 min 30 », dans la langue de l'appli. */
@Composable
fun formatDuration(totalSec: Int): String = formatDuration(LocalContext.current, totalSec)

fun formatDuration(context: Context, totalSec: Int): String {
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return when {
        h > 0 -> context.getString(R.string.dur_h_min, h, m)
        s == 0 -> context.getString(R.string.dur_min, m)
        m == 0 -> context.getString(R.string.dur_s, s)
        else -> context.getString(R.string.dur_min_s, m, s)
    }
}

@Composable
fun formatSeconds(sec: Int): String = if (sec < 60) stringResource(R.string.dur_s, sec) else formatDuration(sec)
