package com.jpnlnx.ct.ui

import android.app.Activity
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.text.format.DateFormat
import java.util.Date
import kotlinx.coroutines.delay
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpnlnx.ct.R
import com.jpnlnx.ct.core.Category
import com.jpnlnx.ct.core.CooldownMode
import com.jpnlnx.ct.core.Exercise
import com.jpnlnx.ct.core.ForTime
import com.jpnlnx.ct.core.PhaseType
import com.jpnlnx.ct.core.Section
import com.jpnlnx.ct.core.Pattern
import com.jpnlnx.ct.core.StrapHeight
import com.jpnlnx.ct.core.MovementPattern
import com.jpnlnx.ct.core.WorkoutFormat
import com.jpnlnx.ct.workout.WorkoutEngine
import com.jpnlnx.ct.workout.WorkoutService

/** Recherche web du tutoriel d'un exercice, avec le moteur de recherche du téléphone. */
fun openVideoSearch(context: Context, e: Exercise, onFail: () -> Unit) = openVideoSearch(context, e.name, onFail)

/** Même recherche à partir du nom seul (liste de la bibliothèque). */
fun openVideoSearch(context: Context, name: String, onFail: () -> Unit) {
    val intent = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, "$name tutorial")
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        onFail()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val s by WorkoutEngine.state.collectAsStateWithLifecycle()
    val entities by vm.exerciseEntities.collectAsStateWithLifecycle()
    val favoriteIds = remember(entities) { entities.filter { it.favorite }.map { it.id }.toSet() }
    val tooHard = remember(entities) { entities.associate { it.id to it.tooHard } }
    val appPrefs by vm.app.collectAsStateWithLifecycle()
    // Grand format : chrono et nom de l'exercice lisibles à 2 ou 3 m, téléphone posé au sol.
    val big = appPrefs.bigDisplay
    val nameSize = if (big) 44.sp else MaterialTheme.typography.headlineMedium.fontSize
    var confirmStop by remember { mutableStateOf(false) }
    var infoFor by remember { mutableStateOf<Exercise?>(null) }
    // Changer : un autre exercice, un exercice sans matériel, ou « Pas en ce moment », rangés dans une feuille
    // pour garder l'écran de séance lisible.
    var changeFor by remember { mutableStateOf<Exercise?>(null) }
    BackHandler(enabled = s.running) { confirmStop = true }

    // L'écran reste allumé et en portrait tant que la séance est affichée.
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        val activity = context as? Activity
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        onDispose {
            view.keepScreenOn = false
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    val phase = s.phase
    if (phase == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.session_preparing), color = TextMuted) }
        return
    }
    val color = phaseColor(phase.type)
    // Fait avancer l'heure de fin affichée pendant une pause (l'état ne change plus).
    val nowTick by produceState(0L) { while (true) { delay(15_000); value++ } }
    val plan = s.plan
    val blocks = plan?.blocks?.size ?: 0
    val exercising = phase.type == PhaseType.EFFORT || phase.type == PhaseType.WARMUP || phase.type == PhaseType.COOLDOWN
    val amrap = phase.type == PhaseType.AMRAP
    val forTime = phase.type == PhaseType.FOR_TIME
    val steps = s.forTimeSteps
    val stepEx = s.stepExercise

    // Toucher n'importe où (hors boutons, qui gardent leur action) met en pause ou reprend.
    val tapToPause = stringResource(if (s.paused) R.string.resume else R.string.pause)
    Column(
        Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClickLabel = tapToPause,
            ) { WorkoutService.send(context, WorkoutService.ACTION_PAUSE) }
    ) {
        // Bandeau coloré par phase.
        Column(
            Modifier
                .fillMaxWidth()
                .background(color)
                .phaseMotif(phase.type)
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // Forme de la phase, en plus de la couleur du bandeau.
                PhaseIcon(phase.type, Color.White, Modifier.size(if (big) 32.dp else 24.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    phaseLabel(phase).uppercase() + if (s.paused) " · " + stringResource(R.string.paused_upper) else "",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (big) 28.sp else 20.sp,
                    modifier = Modifier.weight(1f),
                )
                // Temps restant avant la fin de la séance.
                Column(horizontalAlignment = Alignment.End) {
                    Text(stringResource(R.string.ends_in), color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                    Text(formatClock(s.totalRemainingSec), color = Color.White, fontWeight = FontWeight.Medium, fontSize = if (big) 28.sp else 20.sp)
                    // Heure de fin prévue, discrète ; tenue à jour pendant une pause.
                    val endAt = nowTick.let { System.currentTimeMillis() + s.totalRemainingSec * 1000L }
                    Text(
                        stringResource(R.string.ends_at, DateFormat.getTimeFormat(context).format(Date(endAt))),
                        color = Color.White.copy(alpha = 0.8f),
                        fontSize = 12.sp,
                    )
                }
            }
            val hasForce = plan?.force?.isNotEmpty() == true
            val where = when {
                // Finisher : « Finisher · Tour 3/8 ».
                phase.finisher -> stringResource(R.string.finisher) +
                    if (phase.round > 0) " · " + stringResource(R.string.where_tabata, phase.round, phase.rounds) else ""
                phase.type == PhaseType.WARMUP -> stringResource(R.string.where_exercise, phase.position + 1, plan?.warmup?.size ?: 0)
                phase.type == PhaseType.COOLDOWN -> stringResource(R.string.where_stretch, phase.position + 1, plan?.cooldown?.size ?: 0)
                // Movement Pattern : « Tour 2/4 – HINGE (4/9) » (pendant une transition : l'exercice qui suit).
                phase.pattern != Pattern.NONE && phase.block >= 0 ->
                    stringResource(R.string.where_round_pattern, phase.block + 1, blocks, phase.pattern.text(), phase.position + 1, plan?.settings?.let { MovementPattern.roundSize(it) } ?: 0)
                phase.section == Section.FORCE && phase.set > 0 -> stringResource(R.string.where_force_round, phase.set, plan?.forceSets ?: 0)
                phase.section == Section.FORCE -> stringResource(R.string.where_force)
                phase.format == WorkoutFormat.TABATA && phase.round > 0 ->
                    stringResource(R.string.where_tabata, phase.round, phase.rounds) + " · " +
                        stringResource(R.string.where_exercise, phase.block * 4 + phase.position + 1, plan?.blockExercises?.size ?: 0)
                phase.format == WorkoutFormat.EMOM && phase.round > 0 ->
                    stringResource(R.string.where_block, phase.block + 1, blocks) + " · " + stringResource(R.string.where_minute, phase.round, phase.rounds)
                phase.format == WorkoutFormat.MOBILITY && phase.block >= 0 -> stringResource(
                    if (plan?.blocks?.getOrNull(phase.block)?.firstOrNull()?.exercise?.category == Category.COOLDOWN) R.string.where_mobility_stretch
                    else R.string.where_mobility_joint,
                    phase.position + 1, plan?.blocks?.getOrNull(phase.block)?.size ?: 0,
                )
                phase.format == WorkoutFormat.HIIT && phase.round > 0 ->
                    stringResource(R.string.where_block, phase.block + 1, blocks) + " · " + stringResource(R.string.where_tabata, phase.round, phase.rounds)
                phase.format == WorkoutFormat.PYRAMID && phase.round > 0 ->
                    stringResource(R.string.where_pyramid, phase.block / 2 + 1, blocks / 2) + " · " + stringResource(R.string.where_step, phase.round, phase.rounds)
                amrap -> stringResource(R.string.where_block, phase.block + 1, blocks)
                forTime -> stringResource(R.string.where_block, phase.block + 1, blocks) + " · " +
                    stringResource(R.string.where_tabata, s.step / phase.group.size.coerceAtLeast(1) + 1, phase.rounds) + " · " +
                    stringResource(R.string.where_exercise, s.step % phase.group.size.coerceAtLeast(1) + 1, phase.group.size)
                hasForce && phase.section == Section.CIRCUIT && phase.block >= 0 -> stringResource(R.string.where_circuit_block, phase.block + 1, blocks) +
                    if (phase.type == PhaseType.EFFORT) " · " + stringResource(R.string.where_exercise, phase.position + 1, 4) else ""
                phase.block >= 0 && phase.type == PhaseType.EFFORT ->
                    stringResource(R.string.where_block, phase.block + 1, blocks) + " · " + stringResource(R.string.where_exercise, phase.position + 1, 4)
                phase.block >= 0 -> stringResource(R.string.where_block, phase.block + 1, blocks)
                else -> ""
            }
            if (where.isNotEmpty()) Text(where, color = Color.White.copy(alpha = 0.9f))
        }
        // Avancement de toute la séance : anneau fin autour du chrono (double anneau).
        val totalSec = remember(s.phases) { s.phases.sumOf { it.durationSec }.coerceAtLeast(1) }
        val sessionProgress = (1f - s.totalRemainingSec / totalSec.toFloat()).coerceIn(0f, 1f)

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (forTime && stepEx != null) {
                // For Time : l'exercice à faire et son objectif ; le bouton « Fait » passe au suivant.
                Text(stepEx.name, style = MaterialTheme.typography.headlineMedium, fontSize = nameSize, lineHeight = nameSize * 1.1f, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                val t = ForTime.target(stepEx)
                Text(
                    if (t.timed) stringResource(R.string.for_time_hold, s.holdRemainingSec ?: t.seconds)
                    else stringResource(if (t.perSide) R.string.for_time_reps_side else R.string.for_time_reps, t.reps),
                    style = MaterialTheme.typography.titleLarge,
                    color = Accent,
                    fontWeight = FontWeight.SemiBold,
                )
            } else if (amrap) {
                Text(stringResource(R.string.amrap_help), color = TextMuted, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                phase.group.forEach { e ->
                    Text(e.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                }
            } else {
                if (!exercising) Text(stringResource(R.string.next), color = TextMuted, style = MaterialTheme.typography.titleMedium)
                Text(
                    (if (exercising) phase.exercise?.name else phase.next?.name) ?: "",
                    style = MaterialTheme.typography.headlineMedium,
                    fontSize = nameSize,
                    lineHeight = nameSize * 1.1f,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
            }
            // Sangles : la hauteur à régler avant l'exercice qui suit, dès le début de la transition.
            if (phase.straps != StrapHeight.NONE) {
                Text(
                    stringResource(
                        when (phase.straps) {
                            StrapHeight.LOW -> R.string.straps_now_low
                            StrapHeight.HIGH -> R.string.straps_now_high
                            else -> R.string.straps_now_mid
                        }
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    color = TransitionOrange,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                )
            }
            // Actions sur l'exercice affiché : favori, vidéo, changer, trop dur, trop facile.
            val shown = if (forTime) stepEx else if (exercising || amrap) phase.exercise else phase.next
            val noVideo = stringResource(R.string.msg_no_video_app)
            if (shown != null) {
                FlowRow(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                    val routine = shown.category.isRoutine
                    if (!routine && !amrap) {
                        val fav = shown.id in favoriteIds
                        TextButton(onClick = { vm.toggleExerciseFavorite(shown.id) }) {
                            Text(if (fav) "★ " + stringResource(R.string.favorite) else "☆ " + stringResource(R.string.add_favorite), color = Accent)
                        }
                    }
                    if (!amrap) {
                        TextButton(onClick = { infoFor = shown }) {
                            Text("ⓘ " + stringResource(R.string.info_button), color = Accent)
                        }
                    }
                    if (!amrap) {
                        TextButton(onClick = { openVideoSearch(context, shown) { vm.toast(noVideo) } }) {
                            Text("▶ " + stringResource(R.string.watch_video), color = Accent)
                        }
                    }
                    if (s.swapTarget != null) {
                        TextButton(onClick = { changeFor = s.swapTarget }) { Text("⇄ " + stringResource(R.string.swap), color = Accent) }
                    }
                    if (!routine && phase.type == PhaseType.EFFORT) {
                        val level = tooHard[shown.id] ?: 0
                        TextButton(onClick = { vm.markTooHard(shown) }, enabled = level < Exercise.TOO_HARD_EXCLUDED) {
                            Text(
                                stringResource(if (level >= Exercise.TOO_HARD_LESS) R.string.too_hard_again else R.string.too_hard),
                                color = if (level < Exercise.TOO_HARD_EXCLUDED) DangerRed else TextMuted,
                            )
                        }
                        TextButton(onClick = { vm.markTooEasy(shown) }, enabled = level > Exercise.TOO_EASY_EXCLUDED) {
                            Text(
                                stringResource(if (level <= Exercise.TOO_EASY_LESS) R.string.too_easy_again else R.string.too_easy),
                                color = if (level > Exercise.TOO_EASY_EXCLUDED) EffortGreen else TextMuted,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            val sessionText = stringResource(R.string.ring_session, (sessionProgress * 100).toInt())
            // Anneaux lissés entre deux pas du chrono (100 ms), pour un décompte fluide.
            val smoothSession = rememberSmoothProgress(sessionProgress)
            val smoothExercise = rememberSmoothProgress(if (forTime) s.step / steps.size.coerceAtLeast(1).toFloat() else s.progress)
            // Double anneau : l'anneau fin extérieur (bleu nuit, pour ne pas se confondre avec le vert de l'effort) pour la séance, l'anneau épais intérieur pour l'exercice.
            // Il prend la place qui reste une fois le nom, les boutons, la légende et l'exercice suivant posés : sur
            // un petit écran ou en grand texte, il rétrécit au lieu de pousser l'exercice suivant hors de l'écran.
            BoxWithConstraints(
                Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                val outer = minOf(maxWidth, maxHeight, if (big) 344.dp else 280.dp).coerceAtLeast(120.dp)
                val outerStroke = outer * 0.022f
                val ringSize = outer - (outerStroke + outer * 0.05f) * 2
                // Chiffres à l'échelle de l'anneau, quelle que soit la taille de texte du téléphone.
                val density = LocalDensity.current
                fun ringSp(ratio: Float) = with(density) { (ringSize * ratio).toSp() }
                ProgressRing(
                    progress = smoothSession,
                    color = Accent2,
                    trackColor = MaterialTheme.colorScheme.secondaryContainer,
                    size = outer,
                    stroke = outerStroke,
                    modifier = Modifier.semantics { contentDescription = sessionText },
                ) {
                    ProgressRing(
                        progress = smoothExercise,
                        color = if (s.resumeSec > 0) Accent else color,
                        trackColor = SoftGrey,
                        size = ringSize,
                        stroke = ringSize * 0.07f,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            // Reprise après une pause (« Resume, Get ready, Go ») : secondes restantes à la place du chrono, qui reste arrêté.
                            if (s.resumeSec > 0) {
                                Text(stringResource(R.string.resume_in), color = Accent, fontSize = ringSp(0.07f), fontWeight = FontWeight.SemiBold)
                                Text("${s.resumeSec}", fontSize = ringSp(0.4f), lineHeight = ringSp(0.4f), fontWeight = FontWeight.Light, color = Accent)
                            } else {
                                // For Time : le chrono monte, plafond affiché dessous.
                                val numberSp = ringSp(if (amrap || forTime) 0.23f else 0.45f)
                                Text(
                                    if (forTime) formatClock(s.elapsedSec) else if (amrap) formatClock(s.remainingSec) else "${s.remainingSec}",
                                    fontSize = numberSp,
                                    lineHeight = numberSp,
                                    fontWeight = FontWeight.Light,
                                    color = if (s.paused) TextMuted else MaterialTheme.colorScheme.onBackground,
                                )
                                if (forTime) Text(stringResource(R.string.for_time_cap, ForTime.CAP_MIN), color = TextMuted, fontSize = ringSp(0.06f))
                            }
                        }
                    }
                }
            }
            // Légende du double anneau.
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                RingLegend(if (s.resumeSec > 0) Accent else color, stringResource(R.string.ring_exercise))
                RingLegend(Accent, sessionText)
            }
            // Circuit : les 4 exercices du bloc en pastilles, l'exercice en cours allongé.
            if (phase.format == WorkoutFormat.CIRCUIT && phase.block >= 0 && phase.position in 0..3 &&
                (phase.type == PhaseType.EFFORT || phase.type == PhaseType.TRANSITION)
            ) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (i in 0..3) {
                        Box(
                            Modifier
                                .size(width = if (i == phase.position) 22.dp else 8.dp, height = 8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (i <= phase.position) color else MaterialTheme.colorScheme.outline)
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            if (forTime) {
                Button(
                    onClick = { WorkoutEngine.stepDone() },
                    enabled = !s.paused,
                    modifier = Modifier.fillMaxWidth().height(72.dp),
                ) { Text(stringResource(R.string.for_time_done), fontSize = 24.sp) }
                steps.getOrNull(s.step + 1)?.let { n ->
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.next_name, n.name), color = TextMuted, textAlign = TextAlign.Center)
                }
            } else if (amrap) {
                val rounds = s.rounds[phase.block] ?: 0
                Text(stringResource(R.string.amrap_rounds), color = TextMuted)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { WorkoutEngine.addRound(-1) }, enabled = rounds > 0) { Text("−", fontSize = 24.sp) }
                    Text("$rounds", fontSize = 48.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 24.dp))
                    Button(
                        onClick = { WorkoutEngine.addRound(1) },
                        modifier = Modifier.size(width = 120.dp, height = 64.dp),
                    ) { Text(stringResource(R.string.amrap_plus_one), fontSize = 20.sp) }
                }
            } else if ((exercising || phase.type == PhaseType.EFFORT) && phase.next != null && phase.next != phase.exercise) {
                Text(stringResource(R.string.next_name, phase.next!!.name), color = TextMuted, textAlign = TextAlign.Center,
                    fontSize = if (big) 24.sp else MaterialTheme.typography.bodyLarge.fontSize)
            }
            if (phase.section == Section.COOLDOWN && plan?.settings?.cooldown == CooldownMode.OFFER) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { WorkoutService.send(context, WorkoutService.ACTION_SKIP_COOLDOWN) }) {
                    Text(stringResource(R.string.skip_cooldown))
                }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ControlButton("⏮", stringResource(R.string.go_back)) { WorkoutEngine.back() }
            ControlButton(if (s.paused) "▶\uFE0E" else "⏸\uFE0E", stringResource(if (s.paused) R.string.resume else R.string.pause), big = true) {
                WorkoutService.send(context, WorkoutService.ACTION_PAUSE)
            }
            ControlButton("⏭", stringResource(R.string.skip)) { WorkoutService.send(context, WorkoutService.ACTION_SKIP) }
        }
        TextButton(
            onClick = { confirmStop = true },
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .padding(bottom = 16.dp),
            colors = ButtonDefaults.textButtonColors(contentColor = DangerRed),
        ) { Text(stringResource(R.string.stop_session)) }
    }

    infoFor?.let { e -> ExerciseInfoSheet(e.name, vm.infoText(e), onDismiss = { infoFor = null }) }
    changeFor?.let { e ->
        ChangeSheet(
            e,
            onOther = { vm.swapDuringSession(e) },
            onBodyweight = { vm.bodyweightDuringSession(e) },
            onPause = { vm.pauseDuringSession(e) },
            onDismiss = { changeFor = null },
        )
    }

    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            title = { Text(stringResource(R.string.stop_title)) },
            text = { Text(stringResource(R.string.stop_text)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmStop = false
                    WorkoutService.send(context, WorkoutService.ACTION_STOP)
                }) { Text(stringResource(R.string.stop)) }
            },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text(stringResource(R.string.keep_going)) } },
        )
    }
}

/**
 * Feuille du bouton Changer : un autre exercice (comme avant), un exercice au poids du corps quand le matériel manque,
 * ou « Pas en ce moment » (écarté deux semaines, puis changé).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangeSheet(e: Exercise, onOther: () -> Unit, onBodyweight: () -> Unit, onPause: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
        ) {
            Text(e.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            ChangeChoice(stringResource(R.string.change_other), stringResource(R.string.change_other_help)) { onOther(); onDismiss() }
            if (e.category != Category.BODYWEIGHT && !e.category.isRoutine) {
                ChangeChoice(stringResource(R.string.change_bodyweight), stringResource(R.string.change_bodyweight_help)) { onBodyweight(); onDismiss() }
            }
            ChangeChoice(stringResource(R.string.change_pause), stringResource(R.string.change_pause_help, PAUSE_DAYS)) { onPause(); onDismiss() }
        }
    }
}

@Composable
private fun ChangeChoice(title: String, help: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
    ) {
        Text(title, color = Accent, fontWeight = FontWeight.Medium, fontSize = 18.sp)
        Text(help, style = MaterialTheme.typography.bodySmall, color = TextMuted)
    }
}

/** Fiche du bouton Info : description textuelle de l'exercice, ou invitation à l'écrire dans la bibliothèque. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseInfoSheet(name: String, text: String, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
        ) {
            Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            if (text.isNotBlank()) {
                Text(text, style = MaterialTheme.typography.bodyLarge)
            } else {
                Text(stringResource(R.string.info_empty), style = MaterialTheme.typography.bodyMedium, color = TextMuted)
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.close)) }
        }
    }
}

/** Pastille de couleur et son libellé, sous le double anneau. */
@Composable
private fun RingLegend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(color))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextMuted)
    }
}

@Composable
private fun ControlButton(symbol: String, label: String, big: Boolean = false, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier.size(if (big) 84.dp else 64.dp),
            shape = RoundedCornerShape(50),
            contentPadding = PaddingValues(0.dp),
        ) { Text(symbol, fontSize = if (big) 32.sp else 24.sp) }
        Text(label, style = MaterialTheme.typography.labelMedium, color = TextMuted, modifier = Modifier.padding(top = 4.dp))
    }
}

/** 754 → « 12:34 », 3754 → « 1:02:34 ». */
fun formatClock(totalSec: Int): String {
    val t = totalSec.coerceAtLeast(0)
    val h = t / 3600
    val m = (t % 3600) / 60
    val sec = t % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
