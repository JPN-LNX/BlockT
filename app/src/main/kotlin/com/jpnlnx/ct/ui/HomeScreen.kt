package com.jpnlnx.ct.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.sp
import com.jpnlnx.ct.core.SessionSettings
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalConfiguration
import com.jpnlnx.ct.core.Zone
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import com.jpnlnx.ct.R
import com.jpnlnx.ct.core.CircuitMode
import com.jpnlnx.ct.core.CooldownMode
import com.jpnlnx.ct.core.ExerciseChoice
import com.jpnlnx.ct.core.Equipment
import com.jpnlnx.ct.core.Formats
import com.jpnlnx.ct.core.Program
import com.jpnlnx.ct.core.ProgramWeek
import com.jpnlnx.ct.core.SessionGenerator
import com.jpnlnx.ct.core.WorkoutFormat
import com.jpnlnx.ct.core.MovementPattern
import kotlin.math.roundToInt

private val PRESETS = listOf(15, 20, 30, 45, 60)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(vm: MainViewModel, onGenerated: () -> Unit, onSettings: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    var custom by remember { mutableStateOf(s.totalMinutes !in PRESETS) }
    var busy by remember { mutableStateOf(false) }
    var showSheet by remember { mutableStateOf(false) }
    val open by vm.openSections.collectAsStateWithLifecycle()
    val on = stringResource(R.string.on)
    val off = stringResource(R.string.off)
    val circuit = s.format == WorkoutFormat.CIRCUIT
    /** Movement Pattern coché : réglages imposés, grisés. */
    val locked = s.movementPattern
    val report by vm.patternReport.collectAsStateWithLifecycle()
    val week by vm.programWeek.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        vm.refreshToday()
        vm.loadPatternReport()
    }
    report?.let { r ->
        AlertDialog(
            onDismissRequest = vm::dismissPatternReport,
            title = { Text(stringResource(if (r.cleanup) R.string.cleanup_report_title else R.string.pattern_report_title)) },
            text = {
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        stringResource(if (r.cleanup) R.string.cleanup_report_help else R.string.pattern_report_help),
                        style = MaterialTheme.typography.bodySmall, color = TextMuted,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(r.text, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = vm::dismissPatternReport) { Text(stringResource(R.string.done)) } },
        )
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("BlockT", fontWeight = FontWeight.Bold, color = Accent) },
            actions = {
                IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings)) }
            },
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
        ) {
            val dayMode by vm.dayMode.collectAsStateWithLifecycle()
            val locale = LocalConfiguration.current.locales[0]
            // Grand titre : « Séance du samedi », ou « Séance libre ».
            Text(
                dayMode?.takeIf { it in 1..7 }?.let { stringResource(R.string.day_session, DayOfWeek.of(it).getDisplayName(TextStyle.FULL, locale)) }
                    ?: stringResource(R.string.session_free),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            )
            week?.let { w ->
                ProgramBand(w, stats?.weeks?.lastOrNull()?.sessions ?: 0, vm.plannedSessions(), onSettings)
                Spacer(Modifier.height(20.dp))
            }
            Label(stringResource(R.string.day_prefs))
            DayPresets(vm)

            Spacer(Modifier.height(24.dp))
            Label(stringResource(R.string.total_duration))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PRESETS.forEach { m ->
                    FilterChip(
                        selected = !custom && s.totalMinutes == m,
                        onClick = { custom = false; vm.updateSettings(s.copy(totalMinutes = m)) },
                        label = { Text(stringResource(R.string.dur_min, m)) },
                    )
                }
                FilterChip(selected = custom, onClick = { custom = true }, label = { Text(stringResource(R.string.free)) })
            }
            if (custom) {
                ValueSlider(stringResource(R.string.duration), stringResource(R.string.dur_min, s.totalMinutes), s.totalMinutes, 10, 120, 5) {
                    vm.updateSettings(s.copy(totalMinutes = it))
                }
            }

            Spacer(Modifier.height(24.dp))
            Label(stringResource(R.string.session_summary))
            SessionCard(Program.apply(s, week), circuit) { showSheet = true }
            Spacer(Modifier.height(24.dp))
        }

        if (showSheet) {
            ModalBottomSheet(
                onDismissRequest = { showSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 24.dp)
                ) {
                    Text(
                        stringResource(R.string.customize),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    GroupTitle(stringResource(R.string.group_equipment))
                    Fold("equipment", stringResource(R.string.equipment),
                        s.selected.map { eq -> eq.text() + if (s.selected.size > 1) " ${s.split[eq] ?: 0} %" else "" }.joinToString(" · "),
                        open, vm::toggleSection) {
                        val selected = s.selected
                        Equipment.entries.forEach { eq ->
                            val checked = eq in selected
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !locked) { vm.toggleEquipment(eq) },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(checked = checked, onCheckedChange = { vm.toggleEquipment(eq) }, enabled = !locked)
                                Text(eq.text(), Modifier.weight(1f))
                                if (checked && selected.size > 1) {
                                    Text("${s.split[eq] ?: 0} %", color = Accent, fontWeight = FontWeight.Medium)
                                }
                            }
                            if (checked && selected.size > 1) {
                                Slider(
                                    value = (s.split[eq] ?: 0).toFloat(),
                                    onValueChange = { vm.setPercent(eq, it.roundToInt()) },
                                    valueRange = 0f..100f,
                                    steps = 9,
                                    enabled = !locked,
                                    modifier = Modifier.padding(start = 48.dp),
                                )
                            }
                        }
                    }

                    Fold("zones", stringResource(R.string.zones), s.activeZones.map { it.text() }.joinToString(" · "), open, vm::toggleSection) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Zone.entries.forEach { z ->
                                FilterChip(
                                    selected = z in s.activeZones,
                                    enabled = !locked,
                                    onClick = { vm.toggleZone(z) },
                                    label = { Text(z.text()) },
                                )
                            }
                        }
                        if (!s.allZones) {
                            Text(stringResource(R.string.zones_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                    }

                    GroupTitle(stringResource(R.string.group_format))
                    Fold("format", stringResource(R.string.format), if (locked) "Movement Pattern" else stringResource(formatRes(s.format)), open, vm::toggleSection) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WorkoutFormat.entries.forEach { f ->
                                FilterChip(
                                    selected = !locked && s.format == f,
                                    onClick = { vm.selectFormat(f) },
                                    label = { Text(stringResource(formatRes(f))) },
                                )
                            }
                            // Movement Pattern : un format de plus, qui impose ses réglages (restaurés en choisissant un autre format).
                            FilterChip(
                                selected = locked,
                                onClick = { vm.setMovementPattern(true) },
                                label = { Text("Movement Pattern") },
                            )
                        }
                        Text(
                            if (locked) stringResource(R.string.movement_pattern_help) else stringResource(
                                when (s.format) {
                                    WorkoutFormat.CIRCUIT -> R.string.format_circuit_help
                                    WorkoutFormat.TABATA -> R.string.format_tabata_help
                                    WorkoutFormat.EMOM -> R.string.format_emom_help
                                    WorkoutFormat.AMRAP -> R.string.format_amrap_help
                                    WorkoutFormat.PYRAMID -> R.string.format_pyramid_help
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                        if (s.format == WorkoutFormat.AMRAP && !locked) {
                            ValueSlider(stringResource(R.string.amrap_duration), stringResource(R.string.dur_min, s.amrapMinutes), s.amrapMinutes, Formats.AMRAP_MIN, Formats.AMRAP_MAX, 1) {
                                vm.updateSettings(s.copy(amrapMinutes = it))
                            }
                        }
                    }

                    if (circuit && !locked) {
                        Fold("force", stringResource(R.string.force_block),
                            if (s.forceEnabled) stringResource(R.string.dur_min, s.forceMinutes) else off, open, vm::toggleSection) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.force_block))
                                Text(stringResource(R.string.force_block_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            }
                            Switch(checked = s.forceEnabled, onCheckedChange = { vm.updateSettings(s.copy(forceEnabled = it)) }, enabled = !locked)
                        }
                        if (s.forceEnabled) {
                            ValueSlider(stringResource(R.string.force_duration), stringResource(R.string.dur_min, s.forceMinutes), s.forceMinutes, 5, 60, 5) {
                                vm.updateSettings(s.copy(forceMinutes = it))
                            }
                            ValueSlider(stringResource(R.string.force_exercises), "${s.forceExercises}", s.forceExercises, 1, 6, 1) {
                                vm.updateSettings(s.copy(forceExercises = it))
                            }
                            ValueSlider(stringResource(R.string.force_rounds), "${s.forceSets}", s.forceSets, 1, 6, 1) {
                                vm.updateSettings(s.copy(forceSets = it))
                            }
                            ValueSlider(stringResource(R.string.effort_per_exercise), stringResource(R.string.dur_s, s.forceEffortSec), s.forceEffortSec, 20, 90, 5) {
                                vm.updateSettings(s.copy(forceEffortSec = it))
                            }
                            ValueSlider(stringResource(R.string.rest_between), formatSeconds(s.forceRestSec), s.forceRestSec, 20, 180, 5) {
                                vm.updateSettings(s.copy(forceRestSec = it))
                            }
                            val forceSec = SessionGenerator.plannedForceSeconds(s)
                            val circuitSec = s.totalMinutes * 60 - SessionGenerator.warmupSeconds(s) - SessionGenerator.cooldownSeconds(s) - forceSec
                            Text(
                                if (forceSec == 0) stringResource(R.string.force_no_time)
                                else stringResource(R.string.force_circuit_split, formatDuration(forceSec), formatDuration(circuitSec.coerceAtLeast(0))),
                                color = TextMuted,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        }
                    }

                    Fold("levels", stringResource(R.string.levels), stringResource(circuitModeRes(s.circuitMode)), open, vm::toggleSection) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircuitMode.entries.forEach { m ->
                                FilterChip(
                                    selected = s.circuitMode == m,
                                    enabled = !locked,
                                    onClick = { vm.updateSettings(s.copy(circuitMode = m)) },
                                    label = { Text(stringResource(circuitModeRes(m))) },
                                )
                            }
                        }
                        Text(
                            stringResource(
                                when (s.circuitMode) {
                                    CircuitMode.PYRAMID -> R.string.mode_pyramid_help
                                    CircuitMode.ALTERNATE -> R.string.mode_alternate_help
                                    CircuitMode.LIGHT -> R.string.mode_light_help
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }

                    Fold("choice", stringResource(R.string.exercise_choice),
                        stringResource(if (s.exerciseChoice == ExerciseChoice.FAVORITES) R.string.choice_favorites else R.string.choice_random),
                        open, vm::toggleSection) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExerciseChoice.entries.forEach { c ->
                                FilterChip(
                                    selected = s.exerciseChoice == c,
                                    enabled = !locked,
                                    onClick = { vm.updateSettings(s.copy(exerciseChoice = c)) },
                                    label = {
                                        Text(
                                            when (c) {
                                                ExerciseChoice.FAVORITES -> "★ " + stringResource(R.string.choice_favorites)
                                                ExerciseChoice.RANDOM -> stringResource(R.string.choice_random)
                                            }
                                        )
                                    },
                                )
                            }
                        }
                        Text(
                            stringResource(
                                when (s.exerciseChoice) {
                                    ExerciseChoice.FAVORITES -> R.string.choice_favorites_help
                                    ExerciseChoice.RANDOM -> R.string.choice_random_help
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                    }

                    GroupTitle(stringResource(R.string.group_rhythm))
                    Fold("rhythm", stringResource(if (circuit && s.forceEnabled) R.string.rhythm_circuit else R.string.rhythm),
                        when (s.format) {
                            WorkoutFormat.TABATA -> "20 s / 10 s"
                            WorkoutFormat.CIRCUIT -> "${s.effortSec} s · ${s.transitionSec} s" + if (locked) "" else " · " + formatSeconds(s.pauseSec)
                            else -> formatSeconds(s.pauseSec)
                        },
                        open, vm::toggleSection) {
                        if (circuit) {
                            ValueSlider(stringResource(R.string.effort_per_exercise), stringResource(R.string.dur_s, s.effortSec), s.effortSec, 20, 60, 5, enabled = !locked) {
                                vm.updateSettings(s.copy(effortSec = it))
                            }
                        }
                        if (circuit || s.format == WorkoutFormat.PYRAMID) {
                            ValueSlider(stringResource(R.string.transition_between), stringResource(R.string.dur_s, s.transitionSec), s.transitionSec, 0, 30, 5, enabled = !locked) {
                                vm.updateSettings(s.copy(transitionSec = it))
                            }
                        }
                        if (locked) {
                            Text(stringResource(R.string.movement_pattern_no_pause), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        } else if (s.format != WorkoutFormat.TABATA) {
                            ValueSlider(
                                stringResource(if (s.format == WorkoutFormat.PYRAMID) R.string.pause_between_pyramids else R.string.pause_between_blocks),
                                if (s.pauseSec == 0) stringResource(R.string.none) else formatSeconds(s.pauseSec), s.pauseSec, 0, 180, 15,
                            ) {
                                vm.updateSettings(s.copy(pauseSec = it))
                            }
                        } else {
                            Text(stringResource(R.string.tabata_fixed), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                    }

                    Fold("routine", stringResource(R.string.warmup_cooldown),
                        "${stringResource(R.string.warmup)} ${if (s.warmup) on else off} · ${stringResource(R.string.cooldown)} ${if (s.cooldown != CooldownMode.OFF) on else off}",
                        open, vm::toggleSection) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.warmup))
                                Text(stringResource(R.string.warmup_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            }
                            Switch(checked = s.warmup, onCheckedChange = { vm.updateSettings(s.copy(warmup = it)) })
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.cooldown))
                                Text(
                                    stringResource(
                                        when (s.cooldown) {
                                            CooldownMode.ON -> R.string.cooldown_on
                                            CooldownMode.OFFER -> R.string.cooldown_offer
                                            CooldownMode.OFF -> R.string.cooldown_off
                                        }
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted,
                                )
                            }
                            Switch(
                                checked = s.cooldown != CooldownMode.OFF,
                                onCheckedChange = { vm.updateSettings(s.copy(cooldown = if (it) CooldownMode.OFFER else CooldownMode.OFF)) },
                            )
                        }
                    }
                    TextButton(onClick = { showSheet = false }, modifier = Modifier.align(Alignment.End)) {
                        Text(stringResource(R.string.done))
                    }
                }
            }
        }
        Button(
            onClick = {
                busy = true
                vm.generate { busy = false; onGenerated() }
            },
            enabled = !busy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .height(52.dp),
        ) { Text(stringResource(R.string.generate) + " · " + stringResource(R.string.dur_min, s.totalMinutes), style = MaterialTheme.typography.titleMedium) }
    }
}

fun dayName(day: Int, locale: java.util.Locale, style: TextStyle): String =
    DayOfWeek.of(day).getDisplayName(style, locale).trimEnd('.').replaceFirstChar { it.titlecase(locale) }

/**
 * Section de la feuille « Personnaliser », en carte bleu pâle : icône, titre en gras, résumé des réglages en bleu
 * quand elle est fermée, contenu quand elle est ouverte. L'état ouvert / fermé de chaque section est mémorisé.
 */
@Composable
fun Fold(key: String, title: String, summary: String, open: Set<String>, onToggle: (String) -> Unit, content: @Composable () -> Unit) {
    val expanded = key in open
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Accent.copy(alpha = if (expanded) 0.10f else 0.06f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
    ) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onToggle(key) }
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(36.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { SectionIcon(key, Accent) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    if (!expanded && summary.isNotEmpty()) {
                        Text(summary, color = Accent, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.rotate(if (expanded) 180f else 0f),
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) { content() }
            }
        }
    }
}

/** Icône au trait de chaque section de « Personnaliser ». */
@Composable
private fun SectionIcon(key: String, color: Color) {
    val zoneColors = Zone.entries.map { zoneColor(it) }
    when (key) {
        "equipment" -> EquipmentIcon(Equipment.WEIGHTS, color, Modifier.size(20.dp))
        "force" -> EquipmentIcon(Equipment.PULLUP_BAR, color, Modifier.size(20.dp))
        else -> Canvas(Modifier.size(20.dp)) {
            val w = size.width
            val h = size.height
            val stroke = w * 0.1f
            when (key) {
                // 4 pastilles aux couleurs des zones.
                "zones" -> listOf(Offset(0.28f, 0.28f), Offset(0.72f, 0.28f), Offset(0.28f, 0.72f), Offset(0.72f, 0.72f))
                    .forEachIndexed { i, o -> drawCircle(zoneColors[i], radius = w * 0.17f, center = Offset(w * o.x, h * o.y)) }
                // Un bloc de 4 exercices.
                "format" -> listOf(0.08f, 0.56f).forEach { x ->
                    listOf(0.08f, 0.56f).forEach { y ->
                        drawRoundRect(color, Offset(w * x, h * y), Size(w * 0.36f, h * 0.36f), CornerRadius(w * 0.08f))
                    }
                }
                // Barres de niveau croissantes.
                "levels" -> listOf(0.35f, 0.6f, 0.85f).forEachIndexed { i, top ->
                    val x = w * (0.18f + i * 0.32f)
                    drawLine(color, Offset(x, h * 0.92f), Offset(x, h * (1f - top)), stroke * 1.6f, StrokeCap.Round)
                }
                // Étoile (favoris ou tirage).
                "choice" -> {
                    val path = Path()
                    for (i in 0 until 10) {
                        val r = if (i % 2 == 0) w * 0.48f else w * 0.2f
                        val a = Math.PI / 5 * i - Math.PI / 2
                        val x = w / 2 + r * kotlin.math.cos(a).toFloat()
                        val y = h / 2 + r * kotlin.math.sin(a).toFloat()
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    path.close()
                    drawPath(path, color)
                }
                // Chrono.
                "rhythm" -> {
                    drawCircle(color, radius = w * 0.4f, center = Offset(w / 2, h * 0.55f), style = Stroke(stroke))
                    drawLine(color, Offset(w / 2, h * 0.55f), Offset(w / 2, h * 0.32f), stroke, StrokeCap.Round)
                    drawLine(color, Offset(w * 0.4f, h * 0.06f), Offset(w * 0.6f, h * 0.06f), stroke, StrokeCap.Round)
                }
                // Vague : échauffement et retour au calme.
                else -> {
                    val path = Path().apply {
                        moveTo(0f, h * 0.5f)
                        cubicTo(w * 0.2f, h * 0.1f, w * 0.3f, h * 0.1f, w * 0.5f, h * 0.5f)
                        cubicTo(w * 0.7f, h * 0.9f, w * 0.8f, h * 0.9f, w, h * 0.5f)
                    }
                    drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round))
                }
            }
        }
    }
}

/** Titre de thème dans « Personnaliser ». */
@Composable
private fun GroupTitle(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = TextMuted,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(top = 18.dp, bottom = 10.dp, start = 4.dp),
    )
}

/**
 * Préférences par jour : Libre puis 7 boutons, lundi à dimanche. Un appui sur un jour charge ses réglages
 * enregistrés ; le jour choisi peut recevoir les réglages actuels (Enregistrer) ou les perdre (Supprimer).
 * Libre reprend les réglages de la séance libre, sans enregistrement possible.
 */
@Composable
private fun DayPresets(vm: MainViewModel) {
    val presets by vm.dayPresets.collectAsStateWithLifecycle()
    val mode by vm.dayMode.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    val today = remember { LocalDate.now().dayOfWeek.value }
    fun full(d: Int) = dayName(d, locale, TextStyle.FULL)
    val loadedText = stringResource(R.string.day_loaded, "%s")
    val savedText = stringResource(R.string.day_saved, "%s")
    val deletedText = stringResource(R.string.day_deleted, "%s")

    /** Pastille ronde d'un jour (Libre : pastille allongée), point bleu sous un jour enregistré, jour courant entouré. */
    @Composable
    fun DayButton(label: String, selected: Boolean, saved: Boolean, isToday: Boolean, modifier: Modifier, wide: Boolean = false, onClick: () -> Unit) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                onClick = onClick,
                shape = CircleShape,
                color = if (selected) Accent else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                border = if (isToday && !selected) BorderStroke(2.dp, Accent) else null,
                modifier = (if (wide) Modifier.fillMaxWidth() else Modifier.width(46.dp)).height(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
            Box(
                Modifier
                    .padding(top = 4.dp)
                    .size(6.dp)
                    .background(if (saved) Accent else Color.Transparent, CircleShape)
            )
        }
    }

    // Deux lignes : Libre, L, M, M, puis J, V, S, D.
    val buttons = listOf(0) + (1..7)
    buttons.chunked(4).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { d ->
                if (d == 0) {
                    DayButton(stringResource(R.string.day_free), mode == 0, false, false, Modifier.weight(1f), wide = true) { vm.selectFree() }
                } else {
                    DayButton(DayOfWeek.of(d).getDisplayName(TextStyle.NARROW, locale).uppercase(locale), mode == d, d in presets, d == today, Modifier.weight(1f)) {
                        if (vm.loadDay(d)) vm.toast(loadedText.format(full(d)))
                    }
                }
            }
        }
    }
    val d = mode
    when {
        d == null -> Text(stringResource(R.string.day_prefs_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
        d == 0 -> {}
        else -> {
            if (d !in presets) {
                Text(stringResource(R.string.day_empty, full(d)), style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { vm.saveDay(d); vm.toast(savedText.format(full(d))) }) {
                    Text(stringResource(R.string.day_save, full(d)))
                }
                if (d in presets) {
                    TextButton(onClick = { vm.deleteDay(d); vm.toast(deletedText.format(full(d))) }) {
                        Text(stringResource(R.string.day_delete), color = DangerRed)
                    }
                }
            }
        }
    }
}

/** Petit libellé gris au-dessus d'une partie de l'accueil. */
@Composable
fun Label(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = TextMuted,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(bottom = 10.dp),
    )
}

/** Couleur de pastille de chaque zone. */
@Composable
fun zoneColor(z: Zone): Color = when (z) {
    Zone.UPPER -> Accent
    Zone.LOWER -> EffortGreen
    Zone.CORE -> TransitionOrange
    Zone.FULL -> PauseSlate
}

/** Icône dessinée de chaque matériel, au trait, dans la couleur donnée. */
@Composable
fun EquipmentIcon(eq: Equipment, color: Color, modifier: Modifier = Modifier.size(22.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.09f
        when (eq) {
            Equipment.BODYWEIGHT -> {
                drawCircle(color, radius = w * 0.14f, center = Offset(w / 2, h * 0.18f))
                drawLine(color, Offset(w / 2, h * 0.34f), Offset(w / 2, h * 0.62f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.2f, h * 0.42f), Offset(w * 0.8f, h * 0.42f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w / 2, h * 0.62f), Offset(w * 0.28f, h * 0.92f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w / 2, h * 0.62f), Offset(w * 0.72f, h * 0.92f), stroke, StrokeCap.Round)
            }
            Equipment.WEIGHTS -> {
                drawLine(color, Offset(w * 0.2f, h / 2), Offset(w * 0.8f, h / 2), stroke, StrokeCap.Round)
                drawRoundRect(color, Offset(w * 0.08f, h * 0.25f), Size(w * 0.18f, h * 0.5f), CornerRadius(w * 0.04f))
                drawRoundRect(color, Offset(w * 0.74f, h * 0.25f), Size(w * 0.18f, h * 0.5f), CornerRadius(w * 0.04f))
            }
            Equipment.PULLUP_BAR -> {
                drawLine(color, Offset(w * 0.05f, h * 0.2f), Offset(w * 0.95f, h * 0.2f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.15f, h * 0.2f), Offset(w * 0.15f, h * 0.95f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.85f, h * 0.2f), Offset(w * 0.85f, h * 0.95f), stroke, StrokeCap.Round)
            }
            Equipment.STRAPS -> {
                drawCircle(color, radius = w * 0.07f, center = Offset(w / 2, h * 0.1f))
                drawLine(color, Offset(w / 2, h * 0.12f), Offset(w * 0.25f, h * 0.75f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w / 2, h * 0.12f), Offset(w * 0.75f, h * 0.75f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.12f, h * 0.85f), Offset(w * 0.38f, h * 0.85f), stroke, StrokeCap.Round)
                drawLine(color, Offset(w * 0.62f, h * 0.85f), Offset(w * 0.88f, h * 0.85f), stroke, StrokeCap.Round)
            }
            Equipment.BAND -> {
                drawLine(color, Offset(w * 0.1f, h * 0.08f), Offset(w * 0.9f, h * 0.08f), stroke, StrokeCap.Round)
                drawOval(color, Offset(w * 0.3f, h * 0.08f), Size(w * 0.4f, h * 0.86f), style = Stroke(stroke))
            }
        }
    }
}

/**
 * Carte de la séance : matériels avec leur icône et leur part, pastilles de couleur des zones, format et rythme,
 * puis les options en gris. Un appui ouvre la feuille « Personnaliser ».
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionCard(s: SessionSettings, circuit: Boolean, onClick: () -> Unit) {
    val count = SessionGenerator.exerciseCount(s)
    val blocksText = if (s.movementPattern) MovementPattern.layout(s).let { l ->
        stringResource(R.string.summary_rounds, l.rounds, l.exercises)
    } else when (s.format) {
        WorkoutFormat.CIRCUIT -> (if (s.forceEnabled) stringResource(R.string.circuit_prefix) else "") +
            stringResource(R.string.summary_blocks, SessionGenerator.blockCount(s))
        WorkoutFormat.TABATA -> stringResource(R.string.summary_tabata, count)
        WorkoutFormat.EMOM -> stringResource(R.string.summary_emom, count / 4, count * Formats.EMOM_ROUNDS)
        WorkoutFormat.AMRAP -> stringResource(R.string.summary_amrap, count / 4, s.amrapMinutes)
        WorkoutFormat.PYRAMID -> stringResource(R.string.summary_pyramid, count / Formats.PYRAMID_STEPS.size)
    }
    val formatLine = (if (s.movementPattern) "Movement Pattern" else stringResource(formatRes(s.format))) + when (s.format) {
        WorkoutFormat.CIRCUIT -> " · ${s.effortSec} s / ${s.transitionSec} s"
        WorkoutFormat.AMRAP -> " · " + stringResource(R.string.dur_min, s.amrapMinutes)
        else -> ""
    }
    val extras = buildList {
        if (circuit && s.forceEnabled) add(stringResource(R.string.summary_force_min, s.forceMinutes))
        add(stringResource(circuitModeRes(s.circuitMode)))
        add(if (s.exerciseChoice == ExerciseChoice.FAVORITES) "★ " + stringResource(R.string.choice_favorites) else stringResource(R.string.choice_random))
        if (s.warmup) add(stringResource(R.string.warmup))
        if (s.cooldown != CooldownMode.OFF) add(stringResource(R.string.cooldown))
    }.joinToString(" · ")

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = Accent.copy(alpha = 0.08f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp)) {
            s.selected.forEach { eq ->
                Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    EquipmentIcon(eq, MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.width(12.dp))
                    Text(eq.text(), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    if (s.selected.size > 1) {
                        Text("${s.split[eq] ?: 0} %", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                s.activeZones.forEach { z ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).background(zoneColor(z), CircleShape))
                        Spacer(Modifier.width(6.dp))
                        Text(z.text(), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(formatLine, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            Text(blocksText, style = MaterialTheme.typography.bodyMedium, color = TextMuted)
            Spacer(Modifier.height(4.dp))
            Text(extras, style = MaterialTheme.typography.bodySmall, color = TextMuted)
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.customize) + " ›",
                color = Accent,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.End),
            )
        }
    }
}

/**
 * Bande du programme sur l'accueil : « Semaine 3/5 » et les séances faites cette semaine, ou « Semaine 5/5 · Deload ».
 * Un appui ouvre les paramètres (réglages du programme).
 */
@Composable
private fun ProgramBand(w: ProgramWeek, done: Int, planned: Int, onClick: () -> Unit) {
    val color = if (w.deload) PauseSlate else Accent
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = color.copy(alpha = 0.12f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "S${w.week}/${w.weeks}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = color,
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (w.deload) stringResource(R.string.program_week_deload, w.week, w.weeks)
                    else stringResource(R.string.program_week, w.week, w.weeks),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    stringResource(R.string.program_done, done, planned) + " · " +
                        stringResource(if (w.deload) R.string.program_deload_hint else if (!w.progression) R.string.program_flat_hint else if (w.week == 1) R.string.program_base_hint else R.string.program_up_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = TextMuted,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

@Composable
fun ValueSlider(label: String, valueText: String, value: Int, min: Int, max: Int, step: Int, enabled: Boolean = true, onChange: (Int) -> Unit) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Text(valueText, color = Accent, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(((it - min) / step).roundToInt() * step + min) },
            valueRange = min.toFloat()..max.toFloat(),
            steps = (max - min) / step - 1,
            enabled = enabled,
        )
    }
}
