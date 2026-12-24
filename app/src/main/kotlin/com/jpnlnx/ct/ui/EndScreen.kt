package com.jpnlnx.ct.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpnlnx.ct.R
import com.jpnlnx.ct.workout.WorkoutEngine

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EndScreen(vm: MainViewModel, onHome: () -> Unit) {
    val s by WorkoutEngine.state.collectAsStateWithLifecycle()
    BackHandler(onBack = onHome)
    val plan = s.plan
    /** Effort ressenti choisi (0 : pas encore répondu, -1 : passé). */
    var rpe by rememberSaveable { mutableStateOf(0) }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(
                    stringResource(if (s.completed) R.string.session_done else R.string.session_stopped),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Accent,
                )
            }
            item {
                Panel {
                    Text(stringResource(R.string.real_time, formatDuration((s.activeMs / 1000).toInt())), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.exercises_done, s.done.count { !it.exercise.category.isRoutine }), color = TextMuted)
                    plan?.let { Text(vm.planName(it), color = TextMuted) }
                    if (s.roundList.isNotEmpty()) {
                        Text(stringResource(R.string.amrap_rounds_done, s.roundList.joinToString(" · ")), color = TextMuted)
                    }
                    if (s.forTimeList.isNotEmpty()) {
                        Text(stringResource(R.string.for_time_results, forTimeResults(LocalContext.current, s.forTimeList)), color = TextMuted)
                    }
                }
            }
            // Effort ressenti, de 1 (très facile) à 10 (maximal), enregistré avec la séance.
            item {
                Panel {
                    Text(stringResource(R.string.rpe_title), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.rpe_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 8.dp),
                    ) {
                        (1..10).forEach { n ->
                            val chosen = rpe == n
                            val pick = {
                                rpe = n
                                vm.setRpe(n)
                            }
                            if (chosen) {
                                Button(onClick = pick, shape = CircleShape, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(44.dp)) { Text("$n") }
                            } else {
                                OutlinedButton(onClick = pick, shape = CircleShape, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(44.dp)) { Text("$n") }
                            }
                        }
                    }
                    Text(
                        when {
                            rpe in 1..10 -> stringResource(R.string.rpe_saved, rpe)
                            rpe < 0 -> stringResource(R.string.rpe_skipped)
                            else -> ""
                        },
                        color = TextMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (rpe == 0) {
                        TextButton(onClick = { rpe = -1; vm.setRpe(null) }) { Text(stringResource(R.string.skip)) }
                    }
                }
            }
            items(s.done) { d ->
                Text("• ${d.exercise.name}", color = TextMuted)
            }
        }
        Button(
            onClick = onHome,
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .height(52.dp),
        ) { Text(stringResource(R.string.back_home)) }
    }
}
