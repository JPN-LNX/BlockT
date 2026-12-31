package com.jpnlnx.ct.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpnlnx.ct.R
import com.jpnlnx.ct.core.MovementPattern
import com.jpnlnx.ct.core.Category
import com.jpnlnx.ct.core.Gear
import com.jpnlnx.ct.core.SessionGenerator
import com.jpnlnx.ct.core.StrapHeight
import com.jpnlnx.ct.core.GearItem
import com.jpnlnx.ct.core.Equipment
import com.jpnlnx.ct.core.Exercise
import com.jpnlnx.ct.core.Formats
import com.jpnlnx.ct.core.ForTime
import com.jpnlnx.ct.core.Timeline
import com.jpnlnx.ct.core.WorkoutFormat
import com.jpnlnx.ct.core.PlannedExercise
import com.jpnlnx.ct.core.Section
import com.jpnlnx.ct.core.Pattern
import com.jpnlnx.ct.core.WorkoutPlan

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewScreen(vm: MainViewModel, onBack: () -> Unit, onStart: () -> Unit) {
    val plan by vm.plan.collectAsStateWithLifecycle()
    val locks by vm.locks.collectAsStateWithLifecycle()
    val p = plan ?: run {
        Text(stringResource(R.string.no_plan), Modifier.padding(24.dp))
        return
    }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.preview)) },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back)) }
            },
        )
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { PlanSummary(p) }
            // Matériel à sortir avant Démarrer (rien pour une séance au poids du corps).
            val gear = Gear.of(p)
            if (gear.items.isNotEmpty()) {
                item {
                    Panel {
                        Text(stringResource(R.string.gear_title), fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        gear.items.forEach { g ->
                            Text(
                                "• " + stringResource(
                                    when (g) {
                                        GearItem.DUMBBELLS -> R.string.gear_dumbbells
                                        GearItem.KETTLEBELL -> R.string.gear_kettlebell
                                        GearItem.PULLUP_BAR -> R.string.gear_bar
                                        GearItem.BAND -> R.string.gear_band
                                        GearItem.STRAPS -> when (gear.firstStraps) {
                                            StrapHeight.LOW -> R.string.gear_straps_low
                                            StrapHeight.MID -> R.string.gear_straps_mid
                                            StrapHeight.HIGH -> R.string.gear_straps_high
                                            else -> R.string.gear_straps
                                        }
                                    }
                                ),
                            )
                        }
                    }
                }
            }
            if (p.warmup.isNotEmpty()) {
                item {
                    Panel {
                        Text(stringResource(R.string.warmup) + " · " + formatDuration(p.warmup.size * SessionGenerator.WARMUP_SEC), fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        p.warmup.forEach { e -> RoutineRow(e, vm) }
                    }
                }
            }
            if (p.forceSkipped) {
                item {
                    Panel {
                        Text(stringResource(R.string.force_skipped), color = TransitionOrange)
                    }
                }
            }
            if (p.force.isNotEmpty()) {
                item {
                    val s = p.settings
                    Panel {
                        PanelTitle(stringResource(R.string.force_block) + " · " + formatDuration(p.forceSeconds()), onRedo = vm::regenerateForce)
                        Text(
                            stringResource(R.string.force_detail, p.forceSets, s.forceEffortSec, formatSeconds(s.forceRestSec)),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
                        p.force.forEachIndexed { i, pe ->
                            PlannedRow(pe, vm, SessionGenerator.Place.Force(i), onSwap = { vm.swapForce(i) }, locked = i in locks.force, onLock = { vm.toggleLockForce(i) })
                        }
                    }
                }
            }
            if (p.format == WorkoutFormat.TABATA) {
                item { Text(stringResource(R.string.tabata_fixed), style = MaterialTheme.typography.bodySmall, color = TextMuted) }
            }
            itemsIndexed(p.blocks) { b, block ->
                Panel {
                    val level = block.firstOrNull()?.level ?: 0
                    val ctx = LocalContext.current
                    val title = if (p.movementPattern) stringResource(R.string.round_n, b + 1, p.blocks.size) else when (p.format) {
                        WorkoutFormat.ENDURANCE -> stringResource(R.string.block_n, b + 1)
                        WorkoutFormat.CIRCUIT -> if (p.force.isNotEmpty()) stringResource(R.string.where_circuit_block_n, b + 1) else stringResource(R.string.block_n, b + 1)
                        WorkoutFormat.TABATA -> stringResource(R.string.block_n, b + 1) + " · " + stringResource(R.string.format_tabata)
                        WorkoutFormat.EMOM -> stringResource(R.string.block_n, b + 1) + " · " + stringResource(R.string.emom_block_detail)
                        WorkoutFormat.AMRAP -> stringResource(R.string.block_n, b + 1) + " · AMRAP " + stringResource(R.string.dur_min, p.settings.amrapMinutes)
                        WorkoutFormat.PYRAMID -> stringResource(R.string.where_pyramid_n, b / 2 + 1) + " · " +
                            Formats.PYRAMID_STEPS.drop((b % 2) * 4).take(4).joinToString(" · ") { ctx.getString(R.string.dur_s, it) }
                        WorkoutFormat.HIIT -> stringResource(R.string.block_n, b + 1) + " · " +
                            stringResource(R.string.hiit_block_detail, p.settings.effortSec, p.settings.transitionSec)
                        WorkoutFormat.FOR_TIME -> stringResource(R.string.block_n, b + 1) + " · " +
                            stringResource(R.string.for_time_rhythm, ForTime.ROUNDS, ForTime.CAP_MIN)
                        WorkoutFormat.MOBILITY -> stringResource(
                            if (block.firstOrNull()?.exercise?.category == Category.COOLDOWN) R.string.mobility_stretches else R.string.mobility_joints
                        )
                    }
                    val levelText = block.firstOrNull()?.takeIf { p.movementPattern && it.level in 1..4 }?.let { pe ->
                        stringResource(R.string.level_s, if (pe.levelTo > pe.level) "${pe.level}-${pe.levelTo}" else "${pe.level}")
                    } ?: if (level in 1..4 && !p.settings.mobility) stringResource(R.string.level_n, level) else null
                    PanelTitle(title + (levelText?.let { " · $it" } ?: ""), onRedo = { vm.regenerateBlock(b) })
                    block.forEachIndexed { pos, pe ->
                        PlannedRow(pe, vm, SessionGenerator.Place.InBlock(b, pos), onSwap = { vm.swap(b, pos) }, locked = (b to pos) in locks.blocks, onLock = { vm.toggleLockBlock(b, pos) })
                    }
                }
            }
            p.finisher?.let { f ->
                item {
                    Panel {
                        Text(stringResource(R.string.finisher) + " · " + stringResource(R.string.finisher_detail), fontWeight = FontWeight.SemiBold)
                        PlannedRow(f, vm, SessionGenerator.Place.Finish, onSwap = vm::swapFinisher, locked = locks.finisher, onLock = vm::toggleLockFinisher)
                    }
                }
            }
            if (p.cooldown.isNotEmpty()) {
                item {
                    Panel {
                        Text(
                            stringResource(R.string.cooldown) + " · " + formatDuration(p.cooldown.sumOf { Timeline.cooldownSeconds(it) }),
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(6.dp))
                        p.cooldown.forEach { e -> RoutineRow(e, vm) }
                    }
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(onClick = { vm.regenerate() }, modifier = Modifier.weight(1f).height(52.dp)) { Text(stringResource(R.string.regenerate)) }
            Button(onClick = onStart, modifier = Modifier.weight(1f).height(52.dp)) { Text(stringResource(R.string.start)) }
        }
    }
}

@Composable
fun Panel(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
            .padding(14.dp)
    ) { content() }
}

@Composable
fun PlanSummary(p: WorkoutPlan) {
    val s = p.settings
    Panel {
        Text(
            (if (p.movementPattern) "Movement Pattern" else stringResource(formatRes(p.format))) + " · " +
                (if (p.force.isNotEmpty()) stringResource(R.string.summary_force, p.force.size) + " + " else "") +
                if (p.movementPattern) stringResource(R.string.summary_rounds_plan, p.blocks.size, p.blockExercises.size, formatDuration(p.estimatedSeconds()))
            else stringResource(R.string.summary_plan, p.blocks.size, p.blockExercises.size, formatDuration(p.estimatedSeconds())),
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            if (p.movementPattern) stringResource(R.string.movement_pattern_rhythm, s.effortSec, s.transitionSec, MovementPattern.roundSize(s)) else when (p.format) {
                WorkoutFormat.CIRCUIT -> stringResource(R.string.rhythm_detail, s.effortSec, s.transitionSec, formatSeconds(s.pauseSec))
                WorkoutFormat.ENDURANCE -> stringResource(R.string.endurance_rhythm, s.effortSec, s.transitionSec)
                WorkoutFormat.TABATA -> stringResource(R.string.tabata_fixed)
                WorkoutFormat.EMOM -> stringResource(R.string.format_emom_help)
                WorkoutFormat.AMRAP -> stringResource(R.string.format_amrap_help)
                WorkoutFormat.PYRAMID -> stringResource(R.string.format_pyramid_help)
                WorkoutFormat.MOBILITY -> stringResource(R.string.format_mobility_help)
                WorkoutFormat.FOR_TIME -> stringResource(R.string.format_for_time_help)
                WorkoutFormat.HIIT -> stringResource(R.string.hiit_block_detail, s.effortSec, s.transitionSec) + " · " +
                    stringResource(R.string.pause_between_blocks) + " " + formatSeconds(s.pauseSec)
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
        )
        if (s.selected.size > 1 || p.blockExercises.any { it.complement }) {
            Spacer(Modifier.height(8.dp))
            val actual = p.actualSplit()
            val shown = (s.selected + actual.keys).distinct().sortedBy { it.ordinal }
            shown.forEach { eq ->
                Row {
                    Text(eq.text(), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        stringResource(R.string.split_detail, s.split[eq] ?: 0, actual[eq] ?: 0),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlannedRow(pe: PlannedExercise, vm: MainViewModel, place: SessionGenerator.Place, onSwap: () -> Unit, locked: Boolean, onLock: () -> Unit) {
    var change by remember { mutableStateOf(false) }
    if (change) {
        ChangeSheet(
            pe.exercise,
            onOther = onSwap,
            onBodyweight = { vm.bodyweightInPreview(place) },
            onPause = { vm.pauseInPreview(place) },
            onDismiss = { change = false },
        )
    }
    val context = LocalContext.current
    val noVideo = stringResource(R.string.msg_no_video_app)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(pe.exercise.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 2.dp),
            ) {
                if (pe.pattern != Pattern.NONE) Tag("${pe.position}. ${pe.pattern.text()}", color = Accent)
                Tag(pe.zone.text())
                Tag(levelLabel(pe.exercise.level), color = if (pe.exercise.isHard) HardRed else EffortGreen)
                if (pe.equipment != Equipment.BODYWEIGHT || pe.complement) Tag(pe.equipment.text(), color = Accent)
                if (pe.exercise.favorite) Tag("★ " + stringResource(R.string.favorite_lower), color = Accent)
                if (pe.exercise.lessOften) Tag(stringResource(R.string.too_hard_less), color = TransitionOrange)
                if (pe.complement) Tag(stringResource(R.string.complement), color = TransitionOrange)
                if (pe.section == Section.CIRCUIT && pe.level in 1..4 && pe.exercise.level !in pe.targetLevels) {
                    Tag(stringResource(R.string.level_requested, pe.level), color = TransitionOrange)
                } else if (pe.section == Section.CIRCUIT && pe.level == 0 && pe.hardSlot && !pe.exercise.isHard) {
                    Tag(stringResource(R.string.easy_fallback), color = TransitionOrange)
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        // Cadenas : l'exercice reste à sa place quand on régénère.
        IconToggleButton(checked = locked, onCheckedChange = { onLock() }) {
            Icon(
                if (locked) Icons.Filled.Lock else Icons.Outlined.Lock,
                contentDescription = stringResource(if (locked) R.string.unlock_exercise else R.string.lock_exercise),
                tint = if (locked) Accent else TextMuted,
            )
        }
        TextButton(onClick = { openVideoSearch(context, pe.exercise) { vm.toast(noVideo) } }) { Text("▶", color = Accent) }
        TextButton(onClick = { change = true }, enabled = !locked) { Text(stringResource(R.string.swap)) }
    }
}

/** Titre d'un bloc de l'aperçu, avec le bouton « Refaire » (les exercices verrouillés restent). */
@Composable
private fun PanelTitle(text: String, onRedo: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
        TextButton(onClick = onRedo) { Text(stringResource(R.string.redo_block)) }
    }
}

/** Échauffement ou étirement de l'aperçu, avec le bouton vidéo. */
@Composable
private fun RoutineRow(e: Exercise, vm: MainViewModel) {
    val context = LocalContext.current
    val noVideo = stringResource(R.string.msg_no_video_app)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("• ${e.name}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = TextMuted)
        TextButton(onClick = { openVideoSearch(context, e) { vm.toast(noVideo) } }) { Text("▶", color = Accent) }
    }
}
