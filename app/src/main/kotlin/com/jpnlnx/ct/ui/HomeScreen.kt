package com.jpnlnx.ct.ui

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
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
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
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
import com.jpnlnx.ct.core.Finisher
import com.jpnlnx.ct.core.WARMUP_MINUTES
import com.jpnlnx.ct.core.FormatKey
import com.jpnlnx.ct.core.Formats
import com.jpnlnx.ct.core.ForTime
import com.jpnlnx.ct.core.Program
import com.jpnlnx.ct.core.ProgramWeek
import com.jpnlnx.ct.core.SessionGenerator
import com.jpnlnx.ct.core.WorkoutFormat
import com.jpnlnx.ct.core.Mobility
import com.jpnlnx.ct.core.MovementPattern
import com.jpnlnx.ct.core.Pattern
import kotlin.math.roundToInt

private val PRESETS = listOf(15, 20, 30, 45, 60)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(vm: MainViewModel, onGenerated: () -> Unit, onSettings: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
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
            title = { Text("Swayo", fontWeight = FontWeight.Bold, color = Accent) },
            actions = {
                IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings)) }
            },
        )
        val homeScroll = rememberScrollState()
        // Carte de séance entière à l'écran dès l'ouverture, quel que soit le format : hauteur de la zone qui
        // défile et position de « Votre séance » (libellé et carte) dans son contenu.
        var viewportH by remember { mutableIntStateOf(0) }
        var cardTop by remember { mutableIntStateOf(0) }
        var cardBottom by remember { mutableIntStateOf(0) }
        val cardMargin = with(LocalDensity.current) { 12.dp.roundToPx() }
        LaunchedEffect(viewportH, cardTop, cardBottom, showSheet) {
            if (showSheet || viewportH == 0 || cardBottom == 0) return@LaunchedEffect
            val top = homeScroll.value
            val target = when {
                // Plus haute que l'écran (très grand texte) : son haut en haut de l'écran.
                cardBottom - cardTop + 2 * cardMargin > viewportH -> cardTop - cardMargin
                // Coupée en bas : défilement juste assez pour la voir en entier, au-dessus du bouton Générer.
                cardBottom + cardMargin > top + viewportH -> cardBottom + cardMargin - viewportH
                cardTop - cardMargin < top -> cardTop - cardMargin
                else -> return@LaunchedEffect
            }
            homeScroll.scrollTo(target.coerceAtLeast(0))
        }
        Column(
            Modifier
                .weight(1f)
                .onSizeChanged { viewportH = it.height }
                .verticalScroll(homeScroll)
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
            val whatsNew by vm.whatsNew.collectAsStateWithLifecycle()
            if (whatsNew) {
                WhatsNewCard(vm::dismissWhatsNew)
                Spacer(Modifier.height(20.dp))
            }
            week?.let { w ->
                ProgramBand(w, stats?.weeks?.lastOrNull()?.sessions ?: 0, vm.plannedSessions(), onSettings)
                Spacer(Modifier.height(20.dp))
            }
            Label(stringResource(R.string.day_prefs))
            DayPresets(vm)

            Spacer(Modifier.height(20.dp))
            Column(
                Modifier.onGloballyPositioned { c ->
                    cardTop = c.positionInParent().y.roundToInt()
                    cardBottom = cardTop + c.size.height
                }
            ) {
                Label(stringResource(R.string.session_summary))
                SessionCard(Program.apply(s, week), circuit) { showSheet = true }
            }
            Spacer(Modifier.height(16.dp))
        }

        if (showSheet) {
            // Personnaliser : un sommaire des sections avec leur valeur ; une section touchée s'ouvre seule,
            // en plein écran, et l'on glisse à gauche ou à droite vers la précédente ou la suivante.
            var page by remember { mutableStateOf<String?>(null) }
            ModalBottomSheet(
                onDismissRequest = { showSheet = false; page = null },
                // Pas de fermeture par balayage vers le bas : un glissement de travers entre deux pages la
                // déclenchait. On ferme par le bouton ×, Terminé ou le Retour d'Android (depuis le sommaire).
                sheetState = rememberModalBottomSheetState(
                    skipPartiallyExpanded = true,
                    confirmValueChange = { it != SheetValue.Hidden },
                ),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                // Retour : d'une page au sommaire, du sommaire à l'accueil (ce rappel, le plus récent, passe avant
                // celui de la feuille, que le refus de l'état caché bloquerait).
                BackHandler { if (page != null) page = null else showSheet = false }
                val sections: @Composable () -> Unit = {
                // 8 sections distinctes, une carte titrée chacune : Format, Durée, Rythme, Matériel, Zones du
                // corps, Niveaux, Exercices, Échauffement et retour au calme. Option sans effet dans le format :
                // masquée ; option imposée : carte fixe « Imposé par … », jamais un contrôle grisé sans explication.
                val mobility = s.mobility
                val endurance = s.endurance
                val formatName = if (locked) stringResource(R.string.format_movement_pattern) else stringResource(formatRes(s.format))
                val imposed = stringResource(R.string.imposed_by, formatName)

                // Format : la première section, car il décide de ce qui est proposé en dessous.
                Fold("format", stringResource(R.string.format), formatName, open, vm::toggleSection) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WorkoutFormat.entries.forEach { f ->
                            FilterChip(
                                selected = !locked && s.format == f,
                                onClick = { vm.selectFormat(FormatKey.of(f)) },
                                label = { Text(stringResource(formatRes(f))) },
                            )
                        }
                        // Movement Pattern : un format de plus, qui impose ses réglages (restaurés en choisissant un autre format).
                        FilterChip(
                            selected = locked,
                            onClick = { vm.selectFormat(FormatKey.MOVEMENT_PATTERN) },
                            label = { Text(stringResource(R.string.format_movement_pattern)) },
                        )
                    }
                    // Aide du format choisi, avec le bouton ⓘ qui ouvre sa fiche (avantages, inconvénients, livres).
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (locked) stringResource(R.string.movement_pattern_help) else stringResource(formatHelpRes(s.format)),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            modifier = Modifier.weight(1f),
                        )
                        FormatInfoButton(if (locked) FormatKey.MOVEMENT_PATTERN else FormatKey.of(s.format), vm)
                    }
                }

                Fold("duration", stringResource(R.string.total_duration), stringResource(R.string.dur_min, s.totalMinutes), open, vm::toggleSection) {
                    // Anneau de durée : on glisse le doigt autour (10 à 120 min, par 5), ou on touche une durée toute faite.
                    val durationText = stringResource(R.string.dur_min, s.totalMinutes)
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        DialRing(
                            value = s.totalMinutes,
                            min = 10,
                            max = 120,
                            step = 5,
                            color = Accent,
                            trackColor = MaterialTheme.colorScheme.primaryContainer,
                            size = 200.dp,
                            description = stringResource(R.string.total_duration),
                            valueText = durationText,
                            onChange = { vm.updateSettings(s.copy(totalMinutes = it)) },
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${s.totalMinutes}", fontSize = 56.sp, lineHeight = 56.sp, fontWeight = FontWeight.Light)
                                Text(stringResource(R.string.minutes_label), color = TextMuted, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        Text(
                            stringResource(R.string.duration_ring_help),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                        PRESETS.forEach { m ->
                            FilterChip(
                                selected = s.totalMinutes == m,
                                onClick = { vm.updateSettings(s.copy(totalMinutes = m)) },
                                label = { Text(stringResource(R.string.dur_min, m)) },
                            )
                        }
                    }
                }

                val rhythmTitle = stringResource(R.string.rhythm)
                // Rythme imposé (Movement Pattern, Tabata) : la durée garde son bouton Réglages de base.
                val baseButton: @Composable () -> Unit = {
                    if (!s.hasBaseTiming) {
                        TextButton(onClick = vm::resetFormatTiming) { Text(stringResource(R.string.format_base_settings)) }
                    }
                }
                if (locked) {
                    Fixed("rhythm", rhythmTitle, "${s.effortSec} s · ${s.transitionSec} s · " + stringResource(R.string.none), imposed) { baseButton() }
                } else if (s.format == WorkoutFormat.TABATA) {
                    Fixed("rhythm", rhythmTitle, "20 s / 10 s", stringResource(R.string.tabata_fixed)) { baseButton() }
                } else {
                Fold("rhythm", rhythmTitle,
                    when (s.format) {
                        WorkoutFormat.CIRCUIT -> "${s.effortSec} s · ${s.transitionSec} s · " + formatSeconds(s.pauseSec)
                        WorkoutFormat.HIIT -> "${s.effortSec} s / ${s.transitionSec} s · " + formatSeconds(s.pauseSec)
                        WorkoutFormat.MOBILITY -> "${s.effortSec} s · ${Mobility.STRETCH_SEC} s · ${s.transitionSec} s"
                        WorkoutFormat.ENDURANCE -> "${s.effortSec} s · ${s.transitionSec} s · " + stringResource(R.string.none)
                        WorkoutFormat.FOR_TIME -> stringResource(R.string.for_time_rhythm, ForTime.ROUNDS, ForTime.CAP_MIN) + " · " + formatSeconds(s.pauseSec)
                        WorkoutFormat.EMOM -> "${Formats.EMOM_WORK} s / ${Formats.EMOM_REST} s · " +
                            if (s.pauseSec == 0) stringResource(R.string.none) else formatSeconds(s.pauseSec)
                        WorkoutFormat.AMRAP -> stringResource(R.string.dur_min, s.amrapMinutes) + " · " + formatSeconds(s.pauseSec)
                        else -> formatSeconds(s.pauseSec)
                    },
                    open, vm::toggleSection) {
                    if (s.format == WorkoutFormat.AMRAP) {
                        ValueSlider(stringResource(R.string.amrap_duration), stringResource(R.string.dur_min, s.amrapMinutes), s.amrapMinutes, Formats.AMRAP_MIN, Formats.AMRAP_MAX, 1) {
                            vm.updateSettings(s.copy(amrapMinutes = it))
                        }
                    }
                    if (endurance) {
                        // Endurance douce : efforts longs, de 60 à 120 s par pas de 15 s.
                        ValueSlider(stringResource(R.string.effort_per_exercise), stringResource(R.string.dur_s, s.effortSec),
                            s.effortSec.coerceIn(SessionSettings.ENDURANCE_EFFORT_MIN, SessionSettings.ENDURANCE_EFFORT_MAX),
                            SessionSettings.ENDURANCE_EFFORT_MIN, SessionSettings.ENDURANCE_EFFORT_MAX, 15) {
                            vm.updateSettings(s.copy(effortSec = it))
                        }
                    }
                    if (circuit || s.format == WorkoutFormat.HIIT || mobility) {
                        ValueSlider(stringResource(if (mobility) R.string.mobility_effort else R.string.effort_per_exercise), stringResource(R.string.dur_s, s.effortSec), s.effortSec, 20, 60, 5) {
                            vm.updateSettings(s.copy(effortSec = it))
                        }
                    }
                    if (circuit || s.format == WorkoutFormat.PYRAMID || s.format == WorkoutFormat.HIIT || mobility || endurance) {
                        ValueSlider(stringResource(if (s.format == WorkoutFormat.HIIT) R.string.hiit_rest else R.string.transition_between), stringResource(R.string.dur_s, s.transitionSec), s.transitionSec, 0, 30, 5) {
                            vm.updateSettings(s.copy(transitionSec = it))
                        }
                    }
                    if (mobility) {
                        Text(stringResource(R.string.mobility_rhythm_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    } else if (endurance) {
                        ImposedText(imposed + " : " + stringResource(R.string.endurance_no_pause))
                    } else {
                        ValueSlider(
                            stringResource(if (s.format == WorkoutFormat.PYRAMID) R.string.pause_between_pyramids else R.string.pause_between_blocks),
                            if (s.pauseSec == 0) stringResource(R.string.none) else formatSeconds(s.pauseSec), s.pauseSec, 0, 180, 15,
                        ) {
                            vm.updateSettings(s.copy(pauseSec = it))
                        }
                    }
                    // Réglages de temps mémorisés par format : retour aux réglages de base du format en cours.
                    if (!s.hasBaseTiming) {
                        TextButton(onClick = vm::resetFormatTiming) { Text(stringResource(R.string.format_base_settings)) }
                    }
                }
                }

                if (mobility) {
                    Fixed("equipment", stringResource(R.string.equipment), stringResource(R.string.no_equipment), imposed)
                } else {
                Fold("equipment", stringResource(R.string.equipment),
                    // Movement Pattern : parts égales entre les matériels imposés, sans pourcentage affiché.
                    s.selected.map { eq -> eq.text() + if (s.selected.size > 1 && !locked) " ${s.split[eq] ?: 0} %" else "" }.joinToString(" · "),
                    open, vm::toggleSection) {
                    val selected = s.selected
                    // Movement Pattern : seule la case Poids du corps reste, les autres matériels sont imposés.
                    (if (locked) listOf(Equipment.BODYWEIGHT) else Equipment.entries).forEach { eq ->
                        val checked = eq in selected
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .toggleable(value = checked, role = Role.Checkbox) { vm.toggleEquipment(eq) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Text(eq.text(), Modifier.weight(1f))
                            if (checked && selected.size > 1 && !locked) {
                                Text("${s.split[eq] ?: 0} %", color = Accent, fontWeight = FontWeight.Medium)
                            }
                        }
                        if (checked && selected.size > 1 && !locked) {
                            Slider(
                                value = (s.split[eq] ?: 0).toFloat(),
                                onValueChange = { vm.setPercent(eq, it.roundToInt()) },
                                valueRange = 0f..100f,
                                steps = 9,
                                modifier = Modifier.padding(start = 48.dp),
                            )
                        }
                    }
                    if (locked) {
                        ImposedText(imposed + " : " + (Equipment.entries - Equipment.BODYWEIGHT).map { it.text() }.joinToString(" · "))
                    }
                }
                }

                if (locked) {
                    Fixed("zones", stringResource(R.string.zones), s.activeZones.map { it.text() }.joinToString(" · "), imposed)
                } else {
                Fold("zones", stringResource(R.string.zones), s.activeZones.map { it.text() }.joinToString(" · "), open, vm::toggleSection) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Zone.entries.forEach { z ->
                            FilterChip(
                                selected = z in s.activeZones,
                                onClick = { vm.toggleZone(z) },
                                label = { Text(z.text()) },
                            )
                        }
                    }
                    if (!s.allZones) {
                        Text(stringResource(R.string.zones_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                }
                }

                // Mobilité : ni niveaux ni favoris, ni échauffement ni retour au calme en plus : groupes masqués.
                if (!mobility) {
                if (locked) {
                    Fixed("levels", stringResource(R.string.levels), stringResource(circuitModeRes(s.circuitMode)), imposed)
                    Fixed("choice", stringResource(R.string.section_exercises), stringResource(R.string.choice_random), imposed)
                } else {
                if (endurance) {
                    Fixed("levels", stringResource(R.string.levels), stringResource(circuitModeRes(CircuitMode.LIGHT)), imposed)
                } else {
                Fold("levels", stringResource(R.string.levels), stringResource(circuitModeRes(s.circuitMode)), open, vm::toggleSection) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircuitMode.entries.forEach { m ->
                            FilterChip(
                                selected = s.circuitMode == m,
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
                    // Programme actif : il décale les niveaux de la semaine.
                    week?.let { w ->
                        ImposedText(
                            when {
                                w.deload -> stringResource(R.string.program_note_deload, w.week, w.weeks)
                                w.levelShift > 0 -> stringResource(R.string.program_note_up, w.week, w.weeks)
                                else -> stringResource(R.string.program_note, w.week, w.weeks)
                            },
                            Modifier.padding(top = 8.dp),
                        )
                    }
                }
                }

                // Section Exercices : choix des exercices, puis bloc force (Circuit seulement).
                Fold("choice", stringResource(R.string.section_exercises),
                    stringResource(if (s.exerciseChoice == ExerciseChoice.FAVORITES) R.string.choice_favorites else R.string.choice_random) +
                        (if (s.quiet) " · " + stringResource(R.string.quiet_short) else "") +
                        (if (circuit && s.forceEnabled) " · " + stringResource(R.string.summary_force_min, s.forceMinutes) else "") +
                        if (s.finisherActive) " · " + stringResource(R.string.finisher_short) else "",
                    open, vm::toggleSection) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExerciseChoice.entries.forEach { c ->
                            FilterChip(
                                selected = s.exerciseChoice == c,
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
                    if (circuit) {
                        Spacer(Modifier.height(16.dp))
                        Row(
                            Modifier.fillMaxWidth().toggleable(value = s.forceEnabled, role = Role.Switch) { vm.updateSettings(s.copy(forceEnabled = it)) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.force_block_option))
                                Text(stringResource(R.string.force_block_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            }
                            Switch(checked = s.forceEnabled, onCheckedChange = null)
                        }
                        if (s.forceEnabled) {
                            ValueSlider(stringResource(R.string.force_duration), stringResource(R.string.dur_min, s.forceMinutes), s.forceMinutes, 5, 60, 5) {
                                vm.updateSettings(s.copy(forceMinutes = it))
                            }
                            val forceSec = SessionGenerator.plannedForceSeconds(s)
                            val circuitSec = s.totalMinutes * 60 - SessionGenerator.warmupSeconds(s) - SessionGenerator.cooldownSeconds(s) - forceSec - Finisher.seconds(s)
                            Text(
                                if (forceSec == 0) stringResource(R.string.force_no_time)
                                else stringResource(R.string.force_circuit_split, formatDuration(forceSec), formatDuration(circuitSec.coerceAtLeast(0))),
                                color = TextMuted,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                    // Options rarement changées : repliées sous « Plus d'options », avec leurs valeurs hors défaut.
                    val forceDetails = circuit && s.forceEnabled && !s.hasDefaultForceDetails
                    MoreOptions(
                        listOfNotNull(
                            stringResource(R.string.quiet_short).takeIf { s.quiet },
                            stringResource(R.string.more_force_details, s.forceExercises, s.forceSets, s.forceEffortSec, s.forceRestSec).takeIf { forceDetails },
                            stringResource(R.string.finisher_short).replaceFirstChar { it.uppercase() }.takeIf { s.finisherActive },
                        ),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().toggleable(value = s.quiet, role = Role.Switch) { vm.updateSettings(s.copy(quiet = it)) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.quiet_mode))
                                Text(stringResource(R.string.quiet_mode_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            }
                            Switch(checked = s.quiet, onCheckedChange = null)
                        }
                    if (circuit) {
                        if (s.forceEnabled) {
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
                        }
                        // Finisher : Tabata de 4 min sur un exercice, à la fin du circuit (décoché par défaut).
                        if (!s.movementPattern) {
                        Spacer(Modifier.height(16.dp))
                        Row(
                            Modifier.fillMaxWidth().toggleable(value = s.finisher, role = Role.Switch) { vm.updateSettings(s.copy(finisher = it)) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.finisher_option))
                                Text(stringResource(R.string.finisher_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                            }
                            Switch(checked = s.finisher, onCheckedChange = null)
                        }
                        }
                    }
                    }
                }
                }

                Fold("routine", stringResource(R.string.warmup_cooldown),
                    "${stringResource(R.string.warmup)} ${if (s.warmup) stringResource(R.string.dur_min, s.warmupMinutes) else off} · ${stringResource(R.string.cooldown)} " +
                        stringResource(
                            when (s.cooldown) {
                                CooldownMode.ON -> R.string.cooldown_on
                                CooldownMode.OFFER -> R.string.cooldown_offer
                                CooldownMode.OFF -> R.string.cooldown_off
                            }
                        ),
                    open, vm::toggleSection) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(value = s.warmup, role = Role.Switch) { vm.updateSettings(s.copy(warmup = it)) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.warmup))
                            Text(stringResource(R.string.warmup_count_help, s.warmupCount), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                        }
                        Switch(checked = s.warmup, onCheckedChange = null)
                    }
                    // Durée de l'échauffement (3, 5 ou 8 min) : sous « Plus d'options », sa valeur affichée si elle n'est pas 5 min.
                    if (s.warmup) MoreOptions(
                        listOfNotNull(
                            stringResource(R.string.more_warmup_minutes, s.warmupMinutes).takeIf { s.warmupMinutes != SessionSettings.DEFAULT_WARMUP_MINUTES },
                        ),
                    ) {
                        Text(stringResource(R.string.warmup_duration))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            WARMUP_MINUTES.forEach { m ->
                                FilterChip(
                                    selected = s.warmupMinutes == m,
                                    onClick = { vm.updateSettings(s.copy(warmupMinutes = m)) },
                                    label = { Text(stringResource(R.string.dur_min, m)) },
                                )
                            }
                        }
                    }
                    // Retour au calme : ses 3 modes ici seulement (ils étaient aussi dans les Paramètres).
                    Text(stringResource(R.string.cooldown), Modifier.padding(top = 8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(CooldownMode.ON to R.string.cooldown_on, CooldownMode.OFFER to R.string.cooldown_offer, CooldownMode.OFF to R.string.cooldown_off)
                            .forEach { (mode, label) ->
                                FilterChip(
                                    selected = s.cooldown == mode,
                                    onClick = { vm.updateSettings(s.copy(cooldown = mode)) },
                                    label = { Text(stringResource(label)) },
                                )
                            }
                    }
                    Text(stringResource(R.string.cooldown_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                }
                }
                }
                // Sections affichées, dans l'ordre : Mobilité n'a ni niveaux, ni choix des exercices, ni routines.
                val keys = buildList {
                    addAll(listOf("format", "duration", "rhythm", "equipment", "zones"))
                    if (!s.mobility) addAll(listOf("levels", "choice", "routine"))
                }
                val current = page
                if (current == null) {
                    Column(
                        Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 24.dp)
                    ) {
                        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.customize),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = { showSheet = false }) {
                                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.done))
                            }
                        }
                        CompositionLocalProvider(LocalSectionMode provides SectionMode.Summary { page = it }) { sections() }
                        TextButton(onClick = { showSheet = false }, modifier = Modifier.align(Alignment.End)) {
                            Text(stringResource(R.string.done))
                        }
                    }
                } else {
                    val pager = rememberPagerState(initialPage = keys.indexOf(current).coerceAtLeast(0)) { keys.size }
                    val scope = rememberCoroutineScope()
                    Column(Modifier.fillMaxHeight()) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { page = null }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                            }
                            Text(
                                stringResource(sectionTitleRes(keys[pager.currentPage])),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text("${pager.currentPage + 1} / ${keys.size}", color = TextMuted, modifier = Modifier.padding(end = 12.dp))
                        }
                        // Les curseurs gardent leur glissement : le pager ne prend que les gestes qu'ils laissent.
                        HorizontalPager(
                            state = pager,
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.Top,
                            beyondViewportPageCount = 1,
                        ) { i ->
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 24.dp, vertical = 8.dp)
                            ) {
                                CompositionLocalProvider(LocalSectionMode provides SectionMode.Page(keys[i])) { sections() }
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
                                enabled = pager.currentPage > 0,
                            ) { Text("‹ " + stringResource(R.string.tuto_prev)) }
                            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
                                keys.indices.forEach { i ->
                                    Box(
                                        Modifier
                                            .padding(3.dp)
                                            .size(if (i == pager.currentPage) 8.dp else 6.dp)
                                            .background(if (i == pager.currentPage) Accent else TextMuted.copy(alpha = 0.4f), CircleShape)
                                    )
                                }
                            }
                            if (pager.currentPage < keys.size - 1) {
                                TextButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }) {
                                    Text(stringResource(R.string.tuto_next) + " ›")
                                }
                            } else {
                                TextButton(onClick = { page = null }) { Text(stringResource(R.string.done)) }
                            }
                        }
                    }
                }
            }
        }
        // Bouton Générer fixe sous la partie qui défile : une ombre au-dessus quand du contenu continue dessous
        // (petit écran, grand texte), pour que le résumé ne paraisse pas simplement coupé.
        Surface(
            shadowElevation = if (homeScroll.canScrollForward) 8.dp else 0.dp,
            color = MaterialTheme.colorScheme.background,
        ) {
            Button(
                onClick = {
                    busy = true
                    vm.generate { busy = false; onGenerated() }
                },
                enabled = !busy,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .heightIn(min = 52.dp),
            ) {
                Text(
                    stringResource(R.string.generate) + " · " + stringResource(R.string.dur_min, s.totalMinutes),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

fun dayName(day: Int, locale: java.util.Locale, style: TextStyle): String =
    DayOfWeek.of(day).getDisplayName(style, locale).trimEnd('.').replaceFirstChar { it.titlecase(locale) }

/** Rendu des sections de « Personnaliser » : une ligne du sommaire, ou le contenu d'une seule section. */
private sealed interface SectionMode {
    class Summary(val onOpen: (String) -> Unit) : SectionMode
    class Page(val key: String) : SectionMode
}

private val LocalSectionMode = compositionLocalOf<SectionMode> { SectionMode.Page("") }

/** Titre de page de chaque section de « Personnaliser ». */
private fun sectionTitleRes(key: String): Int = when (key) {
    "format" -> R.string.format
    "duration" -> R.string.total_duration
    "rhythm" -> R.string.rhythm
    "equipment" -> R.string.equipment
    "zones" -> R.string.zones
    "levels" -> R.string.levels
    "choice" -> R.string.section_exercises
    else -> R.string.warmup_cooldown
}

/**
 * Section de « Personnaliser ». Dans le sommaire : carte bleu pâle avec icône, titre en gras, valeur en bleu et
 * chevron, qui ouvre la section. Dans sa page : son contenu seul (le titre est dans l'en-tête de la page).
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun Fold(key: String, title: String, summary: String, open: Set<String>, onToggle: (String) -> Unit, content: @Composable () -> Unit) {
    when (val mode = LocalSectionMode.current) {
        is SectionMode.Summary -> SectionRow(key, title, summary, null, Accent) { mode.onOpen(key) }
        is SectionMode.Page -> if (mode.key == key) Column { content() }
    }
}

/** Ligne du sommaire : icône, titre, valeur (et raison d'un réglage imposé), chevron. */
@Composable
private fun SectionRow(key: String, title: String, value: String, reason: String?, iconColor: Color, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = Accent.copy(alpha = 0.06f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(36.dp)
                    .background(MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center,
            ) { SectionIcon(key, iconColor) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                if (value.isNotEmpty()) {
                    Text(value, color = Accent, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (reason != null) ImposedText(reason)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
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
                "rhythm", "duration" -> {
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

/**
 * Réglage imposé par le format, dans « Personnaliser » : carte comme [Fold], sans dépliage, avec la valeur imposée
 * en bleu et la raison en gris (« Imposé par Movement Pattern »).
 */
@Composable
private fun Fixed(key: String, title: String, value: String, reason: String, extra: @Composable () -> Unit = {}) {
    when (val mode = LocalSectionMode.current) {
        is SectionMode.Summary -> SectionRow(key, title, value, reason, TextMuted) { mode.onOpen(key) }
        is SectionMode.Page -> if (mode.key == key) Column {
            Text(value, color = Accent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            ImposedText(reason, Modifier.padding(top = 4.dp))
            extra()
        }
    }
}

/** Ligne grise qui explique un réglage imposé (format, programme). */
@Composable
private fun ImposedText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodySmall, color = TextMuted)
}

/** Titre de thème dans « Personnaliser » et les Paramètres. */
/** Carte « Nouveautés » après une mise à jour : un résumé de la version, fermée d'un toucher sur ×. */
@Composable
private fun WhatsNewCard(onClose: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Accent.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.whats_new_title),
                    Modifier.weight(1f).padding(top = 4.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Accent,
                )
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close)) }
            }
            Text(stringResource(R.string.whats_new_body), Modifier.padding(end = 16.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * Lien « Plus d'options » qui déplie des réglages rarement changés. Replié, il affiche en bleu les valeurs
 * qui ne sont pas celles par défaut (ex. « Mode appartement · Finisher »), pour qu'aucun réglage ne soit oublié.
 */
@Composable
fun MoreOptions(changed: List<String>, content: @Composable () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Spacer(Modifier.height(8.dp))
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = expanded, role = Role.Button) { expanded = it }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(if (expanded) R.string.fewer_options else R.string.more_options), color = Accent, fontWeight = FontWeight.Medium)
            if (!expanded && changed.isNotEmpty()) {
                Text(changed.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }
        Icon(
            if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = Accent,
        )
    }
    if (expanded) Column { content() }
}

@Composable
fun GroupTitle(text: String) {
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
@OptIn(ExperimentalLayoutApi::class)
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
    var copyFrom by remember { mutableStateOf<Int?>(null) }

    /** Pastille ronde d'un jour (Libre : pastille allongée), point bleu sous un jour enregistré, jour courant entouré. */
    @Composable
    fun DayButton(label: String, selected: Boolean, saved: Boolean, isToday: Boolean, modifier: Modifier, wide: Boolean = false, spoken: String = label, onClick: () -> Unit) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(
                onClick = onClick,
                shape = CircleShape,
                color = if (selected) Accent else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                border = if (isToday && !selected) BorderStroke(2.dp, Accent) else null,
                // Lecteur d'écran : nom complet du jour (« mardi ») plutôt que l'initiale, et l'état choisi.
                modifier = (if (wide) Modifier.fillMaxWidth() else Modifier.width(46.dp)).height(46.dp)
                    .semantics { contentDescription = spoken; this.selected = selected },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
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
                    DayButton(DayOfWeek.of(d).getDisplayName(TextStyle.NARROW, locale).uppercase(locale), mode == d, d in presets, d == today, Modifier.weight(1f), spoken = full(d)) {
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
            FlowRow(Modifier.fillMaxWidth()) {
                TextButton(onClick = { vm.saveDay(d); vm.toast(savedText.format(full(d))) }) {
                    Text(stringResource(R.string.day_save, full(d)))
                }
                if (d in presets) {
                    TextButton(onClick = { copyFrom = d }) { Text(stringResource(R.string.day_copy)) }
                    TextButton(onClick = { vm.deleteDay(d); vm.toast(deletedText.format(full(d))) }) {
                        Text(stringResource(R.string.day_delete), color = DangerRed)
                    }
                }
            }
        }
    }
    // « Copier vers… » : les préférences du jour choisi vont aux jours cochés.
    copyFrom?.let { from ->
        var targets by remember(from) { mutableStateOf(emptySet<Int>()) }
        val copiedText = stringResource(R.string.day_copied, "%s")
        AlertDialog(
            onDismissRequest = { copyFrom = null },
            title = { Text(stringResource(R.string.day_copy_title, full(from))) },
            text = {
                Column {
                    (1..7).filter { it != from }.forEach { t ->
                        Row(
                            Modifier.fillMaxWidth().toggleable(value = t in targets, role = Role.Checkbox) {
                                targets = if (it) targets + t else targets - t
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = t in targets, onCheckedChange = null)
                            Spacer(Modifier.width(8.dp))
                            Text(full(t).replaceFirstChar { it.uppercase(locale) } + if (t in presets) " · " + stringResource(R.string.day_copy_replace) else "")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = targets.isNotEmpty(), onClick = {
                    vm.copyDay(from, targets)
                    vm.toast(copiedText.format(targets.sorted().joinToString(", ") { full(it) }))
                    copyFrom = null
                }) { Text(stringResource(R.string.day_copy_confirm)) }
            },
            dismissButton = { TextButton(onClick = { copyFrom = null }) { Text(stringResource(R.string.cancel)) } },
        )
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

/**
 * Couleur de pastille de chaque zone, bien distinctes : haut bleu vif, bas vert, core framboise, full body ambre
 * (mêmes familles que les schémas de mouvement).
 */
fun zoneColor(z: Zone): Color = when (z) {
    Zone.UPPER -> Color(0xFF2D6BFF)
    Zone.LOWER -> Color(0xFF12945F)
    Zone.CORE -> Color(0xFFDB2777)
    Zone.FULL -> Color(0xFFF59E0B)
}

/**
 * Couleur de pastille de chaque schéma de mouvement, une par schéma : jambes en verts (squat vert, charnière
 * bleu-vert, fente vert anis), poussées en bleus (horizontale bleu vif, verticale cyan), tirages (horizontal
 * bleu nuit, éclairci en thème sombre, vertical violet), hang rouge, core framboise, motion ambre.
 */
@Composable
@ReadOnlyComposable
fun patternColor(p: Pattern): Color = when (p) {
    Pattern.SQUAT -> Color(0xFF12945F)
    Pattern.HINGE -> Color(0xFF0D9488)
    Pattern.LUNGE -> Color(0xFF84CC16)
    Pattern.PUSH_H -> Color(0xFF2D6BFF)
    Pattern.PUSH_V -> Color(0xFF06B6D4)
    Pattern.PULL_H -> if (LocalCtColors.current.dark) Color(0xFF9DB0FF) else Color(0xFF1E2F6B)
    Pattern.PULL_V -> Color(0xFF7C3AED)
    Pattern.HANG -> Color(0xFFDC2626)
    Pattern.ROTATION -> Color(0xFFDB2777)
    Pattern.CARRY -> Color(0xFFF59E0B)
    Pattern.NONE -> TextMuted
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
    // Movement Pattern : tours complets, puis le tour partiel à part (« 5 tours de 9 + 5 exercices »).
    val blocksText = if (s.movementPattern) MovementPattern.layout(s).let { l ->
        if (l.partial > 0 && l.fullRounds > 0) stringResource(R.string.summary_rounds_partial, l.fullRounds, l.size, l.partial, l.exercises)
        else stringResource(R.string.summary_rounds, l.rounds, l.size, l.exercises)
    } else when (s.format) {
        WorkoutFormat.CIRCUIT -> (if (s.forceEnabled) stringResource(R.string.circuit_prefix) else "") +
            stringResource(R.string.summary_blocks, SessionGenerator.blockCount(s))
        WorkoutFormat.TABATA -> stringResource(R.string.summary_tabata, count)
        WorkoutFormat.EMOM -> stringResource(R.string.summary_emom, count / 4, count * Formats.EMOM_ROUNDS)
        WorkoutFormat.AMRAP -> stringResource(R.string.summary_amrap, count / 4, s.amrapMinutes)
        WorkoutFormat.PYRAMID -> stringResource(R.string.summary_pyramid, count / Formats.PYRAMID_STEPS.size)
        WorkoutFormat.HIIT -> stringResource(R.string.summary_hiit, count / 4)
        WorkoutFormat.MOBILITY -> stringResource(R.string.summary_mobility, count)
        WorkoutFormat.FOR_TIME -> stringResource(R.string.summary_for_time, count / 4)
        WorkoutFormat.ENDURANCE -> stringResource(R.string.summary_blocks, SessionGenerator.blockCount(s.withEnduranceLocks()))
    }
    val headline = (if (s.movementPattern) stringResource(R.string.format_movement_pattern) else stringResource(formatRes(s.format))) +
        " · " + stringResource(R.string.dur_min, s.totalMinutes)
    val rhythmText = when (s.format) {
        WorkoutFormat.CIRCUIT, WorkoutFormat.HIIT, WorkoutFormat.ENDURANCE -> " · ${s.effortSec} s / ${s.transitionSec} s"
        WorkoutFormat.AMRAP -> " · " + stringResource(R.string.dur_min, s.amrapMinutes)
        WorkoutFormat.EMOM -> " · ${Formats.EMOM_WORK} s / ${Formats.EMOM_REST} s"
        else -> ""
    }
    // Mobilité : ni niveaux, ni favoris, ni échauffement ni retour au calme en plus.
    val extras = if (s.mobility) "" else buildList {
        if (circuit && s.forceEnabled) add(stringResource(R.string.summary_force_min, s.forceMinutes))
        if (s.finisherActive) add(stringResource(R.string.finisher_short))
        add(stringResource(circuitModeRes(if (s.endurance) CircuitMode.LIGHT else s.circuitMode)))
        add(if (s.exerciseChoice == ExerciseChoice.FAVORITES) "★ " + stringResource(R.string.choice_favorites) else stringResource(R.string.choice_random))
        if (s.quiet) add(stringResource(R.string.quiet_short))
        if (s.warmup) add(stringResource(R.string.warmup))
        if (s.cooldown != CooldownMode.OFF) add(stringResource(R.string.cooldown))
    }.joinToString(" · ")

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = Accent.copy(alpha = 0.08f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        // Carte compacte, pour tenir entière à l'écran dès l'ouverture, même avec les 10 schémas de Movement Pattern.
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
            // En tête : format et durée, puis le déroulé ; le matériel et les zones dessous.
            Text(headline, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(blocksText + rhythmText, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(10.dp))
            // Matériels à la suite (icône, nom et part), sur une ligne tant qu'ils tiennent.
            // Mobilité : le matériel coché est sans effet, la carte dit « Sans matériel ».
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (s.mobility) Row(verticalAlignment = Alignment.CenterVertically) {
                    EquipmentIcon(Equipment.BODYWEIGHT, MaterialTheme.colorScheme.onSurface, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.no_equipment), style = MaterialTheme.typography.bodyMedium)
                } else s.selected.forEach { eq ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EquipmentIcon(eq, MaterialTheme.colorScheme.onSurface, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(eq.text(), style = MaterialTheme.typography.bodyMedium)
                        // Movement Pattern : parts égales, sans pourcentage affiché.
                        if (s.selected.size > 1 && !s.movementPattern) {
                            Text(" ${s.split[eq] ?: 0} %", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // Movement Pattern : les schémas dans l'ordre du tour (10, ou 9 sans la barre), pastille de leur couleur.
                if (s.movementPattern) MovementPattern.round(s).forEach { p ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).background(patternColor(p), CircleShape))
                        Spacer(Modifier.width(5.dp))
                        Text(p.text(), style = MaterialTheme.typography.bodySmall)
                    }
                } else s.activeZones.forEach { z ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).background(zoneColor(z), CircleShape))
                        Spacer(Modifier.width(5.dp))
                        Text(z.text(), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            // Options en gris et « Personnaliser › » sur la même ligne, en bas de la carte ; en très grand texte,
            // l'une sous l'autre, pour que les options ne se réduisent pas à un mot par ligne.
            val customize: @Composable () -> Unit = {
                Text(stringResource(R.string.customize) + " ›", color = Accent, fontWeight = FontWeight.Medium)
            }
            if (LocalDensity.current.fontScale > 1.4f) {
                if (extras.isNotEmpty()) Text(extras, style = MaterialTheme.typography.bodySmall, color = TextMuted)
                Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.CenterEnd) { customize() }
            } else Row(verticalAlignment = Alignment.Bottom) {
                Text(extras, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                Spacer(Modifier.width(12.dp))
                customize()
            }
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
