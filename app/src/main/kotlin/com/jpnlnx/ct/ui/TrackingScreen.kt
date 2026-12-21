package com.jpnlnx.ct.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.stringResource
import com.jpnlnx.ct.R
import com.jpnlnx.ct.core.Insights
import com.jpnlnx.ct.core.Stats
import com.jpnlnx.ct.core.StatsPeriod
import com.jpnlnx.ct.core.WorkoutFormat
import com.jpnlnx.ct.core.Zone
import com.jpnlnx.ct.data.SessionEntity
import com.jpnlnx.ct.data.done
import com.jpnlnx.ct.data.plan
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackingScreen(vm: MainViewModel, onRelaunch: () -> Unit) {
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val stats by vm.stats.collectAsStateWithLifecycle()
    val insights by vm.insights.collectAsStateWithLifecycle()
    val period by vm.period.collectAsStateWithLifecycle()
    val app by vm.app.collectAsStateWithLifecycle()
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selected by remember { mutableStateOf<LocalDate?>(LocalDate.now()) }
    val zone = ZoneId.systemDefault()
    val byDay = remember(sessions) { sessions.groupBy { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() } }
    val locale = Locale.getDefault()

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(R.string.tab_tracking)) })
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            stats?.let { st -> item { GoalPanel(st, app.weeklyGoal, vm::setWeeklyGoal) } }
            item {
                Calendar(month, byDay.keys, selected, onMonth = { month = it }, onDay = { selected = it })
            }
            val daySessions = selected?.let { byDay[it] }.orEmpty()
            if (selected != null) {
                item {
                    Column {
                        Text(
                            selected!!.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(locale)).replaceFirstChar { it.uppercase() },
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (daySessions.isEmpty()) Text(stringResource(R.string.no_session_day), color = TextMuted)
                    }
                }
            }
            items(daySessions) { s ->
                SessionCard(s, vm, onRelaunch = {
                    vm.loadPlan(s.plan())
                    onRelaunch()
                })
            }
            insights?.let { ins -> item { StatsPanel(ins, period, vm::setPeriod) } }
        }
    }
}

/** Objectif hebdomadaire : séances de la semaine, série de semaines où l'objectif est atteint. */
@Composable
private fun GoalPanel(st: Stats, goal: Int, onGoal: (Int) -> Unit) {
    val week = st.weeks.lastOrNull()?.sessions ?: 0
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.goal_this_week, week, goal), fontWeight = FontWeight.SemiBold)
                Text(
                    if (week >= goal) stringResource(R.string.goal_reached) else stringResource(R.string.goal_left, goal - week),
                    color = if (week >= goal) EffortGreen else TextMuted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("${st.streakWeeks}", fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = Accent)
                Text(stringResource(R.string.streak_weeks), color = TextMuted, fontSize = 12.sp)
            }
        }
        LinearProgressIndicator(
            progress = { (week.toFloat() / goal).coerceIn(0f, 1f) },
            color = if (week >= goal) EffortGreen else Accent,
            trackColor = SoftGrey,
            drawStopIndicator = {},
            gapSize = 0.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
        )
        ValueSlider(stringResource(R.string.weekly_goal), stringResource(R.string.per_week, goal), goal, 1, 7, 1, onChange = onGoal)
    }
}

@Composable
private fun Calendar(
    month: YearMonth,
    marked: Set<LocalDate>,
    selected: LocalDate?,
    onMonth: (YearMonth) -> Unit,
    onDay: (LocalDate) -> Unit,
) {
    val locale = Locale.getDefault()
    val dark = LocalCtColors.current.dark
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onMonth(month.minusMonths(1)) }) { Text("‹", fontSize = 22.sp) }
            Text(
                month.format(DateTimeFormatter.ofPattern("LLLL yyyy", locale)).replaceFirstChar { it.uppercase() },
                Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.SemiBold,
            )
            TextButton(onClick = { onMonth(month.plusMonths(1)) }) { Text("›", fontSize = 22.sp) }
        }
        Row {
            DayOfWeek.entries.forEach {
                Text(it.getDisplayName(TextStyle.NARROW_STANDALONE, locale), Modifier.weight(1f), textAlign = TextAlign.Center, color = TextMuted, fontSize = 12.sp)
            }
        }
        val first = month.atDay(1)
        val offset = first.dayOfWeek.value - 1
        val cells = offset + month.lengthOfMonth()
        val today = LocalDate.now()
        val accent = Accent
        for (week in 0 until (cells + 6) / 7) {
            Row {
                for (d in 0 until 7) {
                    val dayNum = week * 7 + d - offset + 1
                    Box(
                        Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .padding(3.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (dayNum in 1..month.lengthOfMonth()) {
                            val date = month.atDay(dayNum)
                            val isMarked = date in marked
                            var m = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .clickable { onDay(date) }
                            if (isMarked) m = m.background(CtBlue)
                            if (date == selected) m = m.border(2.dp, if (isMarked) (if (dark) Color.White else Color(0xFF0B2A80)) else accent, CircleShape)
                            Box(m, contentAlignment = Alignment.Center) {
                                Text(
                                    "$dayNum",
                                    color = if (isMarked) Color.White else if (date == today) accent else MaterialTheme.colorScheme.onBackground,
                                    fontWeight = if (isMarked || date == today) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionCard(s: SessionEntity, vm: MainViewModel, onRelaunch: () -> Unit) {
    val plan = remember(s.id) { runCatching { s.plan() }.getOrNull() }
    val done = remember(s.id) { s.done() }
    var open by remember { mutableStateOf(false) }
    val time = Instant.ofEpochMilli(s.startedAt).atZone(ZoneId.systemDefault()).toLocalTime()
    Panel {
        Text(
            time.format(DateTimeFormatter.ofPattern("HH:mm")) + (if (s.completed) "" else " · " + stringResource(R.string.stopped_lower)),
            fontWeight = FontWeight.SemiBold,
        )
        plan?.let {
            Text(vm.planName(it), color = TextMuted)
            if (it.format == WorkoutFormat.CIRCUIT) {
                Text(
                    stringResource(R.string.rhythm_detail, it.settings.effortSec, it.settings.transitionSec, formatSeconds(it.settings.pauseSec)),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted,
                )
            }
        }
        Text(stringResource(R.string.real_time, formatDuration(s.activeSec)) + " · " +
            stringResource(R.string.exercises_done, done.distinctBy { it.id }.count { !it.category.isRoutine }))
        s.rpe?.let { Text(stringResource(R.string.rpe_value, it), color = TextMuted) }
        s.rounds?.takeIf { it.isNotBlank() }?.let { Text(stringResource(R.string.amrap_rounds_done, it.replace(",", " · ")), color = TextMuted) }
        Row {
            TextButton(onClick = { open = !open }) { Text(stringResource(if (open) R.string.hide_exercises else R.string.show_exercises)) }
            Spacer(Modifier.weight(1f))
            if (plan != null) TextButton(onClick = onRelaunch) { Text(stringResource(R.string.relaunch)) }
        }
        if (open) done.distinctBy { it.id }.forEach { Text("• ${it.name}", color = TextMuted, style = MaterialTheme.typography.bodyMedium) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatsPanel(st: Insights, period: StatsPeriod, onPeriod: (StatsPeriod) -> Unit) {
    val locale = Locale.getDefault()
    Panel {
        Text(stringResource(R.string.statistics), fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(StatsPeriod.WEEKS_4 to R.string.period_4w, StatsPeriod.MONTHS_3 to R.string.period_3m, StatsPeriod.ALL to R.string.period_all)
                .forEach { (p, label) -> FilterChip(selected = period == p, onClick = { onPeriod(p) }, label = { Text(stringResource(label)) }) }
        }
        Spacer(Modifier.height(8.dp))
        Row {
            StatTile(stringResource(R.string.stat_total), formatDuration(st.totalSec), Modifier.weight(1f))
            StatTile(stringResource(R.string.stat_per_week), formatDuration(st.weeklyAverageSec), Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row {
            StatTile(stringResource(R.string.stat_sessions), "${st.sessions}", Modifier.weight(1f))
            StatTile(stringResource(R.string.stat_rpe), st.averageRpe?.let { "%.1f / 10".format(locale, it) } ?: "–", Modifier.weight(1f))
        }

        ChartTitle(stringResource(R.string.chart_time_week))
        BarChart(
            values = st.weeks.map { it.seconds },
            labels = st.weeks.map { it.monday.format(DateTimeFormatter.ofPattern("dd/MM")) },
            valueText = { if (it == 0) "" else "${(it + 30) / 60}" },
        )
        ChartTitle(stringResource(R.string.chart_sessions_month))
        BarChart(
            values = st.months.map { it.sessions },
            labels = st.months.map { it.month.format(DateTimeFormatter.ofPattern("LLL", locale)) },
            valueText = { if (it == 0) "" else "$it" },
        )
        ChartTitle(stringResource(R.string.chart_zones))
        val zoneMax = (st.zones.values.maxOrNull() ?: 0).coerceAtLeast(1)
        Zone.entries.forEach { z -> HBar(z.text(), st.zones[z] ?: 0, zoneMax) }
        if (st.equipment.isNotEmpty()) {
            ChartTitle(stringResource(R.string.chart_equipment))
            val eqMax = st.equipment.values.max().coerceAtLeast(1)
            st.equipment.forEach { (c, n) -> HBar(c.text(), n, eqMax) }
        }
        if (st.most.isNotEmpty()) {
            ChartTitle(stringResource(R.string.most_drawn))
            val topMax = st.most.first().second
            st.most.forEach { (name, count) -> HBar(name, count, topMax) }
        }
        if (st.least.isNotEmpty()) {
            ChartTitle(stringResource(R.string.least_drawn))
            st.least.forEach { (name, count) ->
                Row(Modifier.padding(top = 4.dp)) {
                    Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    Text("$count", color = TextMuted, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun ChartTitle(text: String) {
    Spacer(Modifier.height(16.dp))
    Text(text, color = TextMuted, style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(6.dp))
}

/** Barres verticales dessinées sans bibliothèque. */
@Composable
private fun BarChart(values: List<Int>, labels: List<String>, valueText: (Int) -> String) {
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Row(
        Modifier
            .fillMaxWidth()
            .height(120.dp),
        horizontalArrangement = Arrangement.spacedBy(if (values.size > 14) 2.dp else 6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        values.forEachIndexed { i, v ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                if (values.size <= 14) Text(valueText(v), fontSize = 10.sp, color = TextMuted, maxLines = 1)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((80 * v / max).dp.coerceAtLeast(2.dp))
                        .background(if (v > 0) Accent else SoftGrey, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                )
                // Étiquettes une sur deux (ou moins) quand il y a beaucoup de barres.
                val step = when {
                    values.size > 14 -> 4
                    values.size > 8 -> 2
                    else -> 1
                }
                Text(if (i % step == 0 || i == values.lastIndex) labels[i] else "", fontSize = 9.sp, color = TextMuted, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Barre horizontale : libellé, valeur et longueur proportionnelle. */
@Composable
private fun HBar(label: String, value: Int, max: Int) {
    Column(Modifier.padding(top = 6.dp)) {
        Row {
            Text(label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Text("$value", color = TextMuted, style = MaterialTheme.typography.bodyMedium)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).background(SoftGrey, RoundedCornerShape(3.dp))) {
            if (value > 0) {
                Box(
                    Modifier
                        .fillMaxWidth(value.toFloat() / max)
                        .height(6.dp)
                        .background(Accent, RoundedCornerShape(3.dp))
                )
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        Text(label, color = TextMuted, fontSize = 12.sp)
    }
}
