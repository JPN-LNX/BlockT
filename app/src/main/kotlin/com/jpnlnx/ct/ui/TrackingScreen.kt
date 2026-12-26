package com.jpnlnx.ct.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle as UiTextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import kotlin.math.roundToInt
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import com.jpnlnx.ct.core.FormatKey
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalContext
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
import com.jpnlnx.ct.core.ForTime
import com.jpnlnx.ct.core.Insights
import com.jpnlnx.ct.core.Pattern
import com.jpnlnx.ct.core.Stats
import com.jpnlnx.ct.core.StatsPeriod
import com.jpnlnx.ct.core.WorkoutFormat
import com.jpnlnx.ct.core.Zone
import com.jpnlnx.ct.data.SessionEntity
import com.jpnlnx.ct.data.completion
import com.jpnlnx.ct.data.counted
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
import com.jpnlnx.ct.core.SessionReview
import androidx.compose.ui.text.style.TextDecoration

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
    // Séances faites à 75 % au moins : les autres (annulées en amont, arrêtées tôt) n'apparaissent pas.
    val byDay = remember(sessions) { sessions.counted().groupBy { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() } }
    // Format de chaque jour de séance (le dernier de la journée), pour colorer le calendrier.
    val dayFormats = remember(byDay) {
        byDay.mapValues { (_, list) ->
            list.maxBy { it.startedAt }.let { runCatching { it.plan().settings }.getOrNull() }?.let { it.formatKey }
        }
    }
    val locale = Locale.getDefault()

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(R.string.tab_tracking)) })
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            stats?.let { st -> item { GoalPanel(st, app.weeklyGoal, vm::setWeeklyGoal) } }
            item {
                Calendar(month, dayFormats, selected, onMonth = { month = it }, onDay = { selected = it })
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Calendar(
    month: YearMonth,
    marked: Map<LocalDate, FormatKey?>,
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
                            if (isMarked) m = m.background(marked[date]?.let { formatColor(it.format, it == FormatKey.MOVEMENT_PATTERN) } ?: CtBlue)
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
        // Légende : les formats du mois affiché.
        val shown = marked.filterKeys { YearMonth.from(it) == month }.values.filterNotNull().distinct().sortedBy { it.ordinal }
        if (shown.isNotEmpty()) {
            FlowRow(
                Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                shown.forEach { key ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(formatColor(key.format, key == FormatKey.MOVEMENT_PATTERN)))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (key == FormatKey.MOVEMENT_PATTERN) stringResource(R.string.format_movement_pattern) else stringResource(formatRes(key.format)),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                        )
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
    val review = remember(s.id) { SessionReview.of(plan, done) }
    var open by remember { mutableStateOf(false) }
    val time = Instant.ofEpochMilli(s.startedAt).atZone(ZoneId.systemDefault()).toLocalTime()
    Panel {
        Text(
            time.format(DateTimeFormatter.ofPattern("HH:mm")) + (if (s.completed) "" else " · " + stringResource(R.string.stopped_lower)) +
                " · " + stringResource(R.string.completion_percent, s.completion()),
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
            stringResource(R.string.exercises_done_of, review.done, review.planned))
        s.rpe?.let { Text(stringResource(R.string.rpe_value, it), color = TextMuted) }
        s.rounds?.takeIf { it.isNotBlank() }?.let { Text(stringResource(R.string.amrap_rounds_done, it.replace(",", " · ")), color = TextMuted) }
        ForTime.decode(s.forTimes).takeIf { it.isNotEmpty() }?.let {
            Text(stringResource(R.string.for_time_results, forTimeResults(LocalContext.current, it)), color = TextMuted)
        }
        Row {
            TextButton(onClick = { open = !open }) { Text(stringResource(if (open) R.string.hide_exercises else R.string.show_exercises)) }
            Spacer(Modifier.weight(1f))
            if (plan != null) TextButton(onClick = onRelaunch) { Text(stringResource(R.string.relaunch)) }
        }
        if (open) {
            // Exercices faits, puis ceux du plan qui ne l'ont pas été (passés avec « Suivant » ou laissés par un arrêt).
            if (review.skipped.isNotEmpty()) SectionTitle(stringResource(R.string.exercises_done_title))
            done.distinctBy { it.id }.forEach { Text("• ${it.name}", color = TextMuted, style = MaterialTheme.typography.bodyMedium) }
            if (review.skipped.isNotEmpty()) {
                SectionTitle(stringResource(R.string.exercises_skipped_title, review.skipped.size))
                review.skipped.forEach {
                    Text(
                        "• ${it.name}",
                        color = TextMuted,
                        style = MaterialTheme.typography.bodyMedium,
                        textDecoration = TextDecoration.LineThrough,
                    )
                }
            }
        }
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(stringResource(R.string.stat_total), formatDuration(st.totalSec), Modifier.weight(1f))
            StatTile(stringResource(R.string.stat_per_week), formatDuration(st.weeklyAverageSec), Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(stringResource(R.string.stat_sessions), "${st.sessions}", Modifier.weight(1f))
            StatTile(stringResource(R.string.stat_rpe), st.averageRpe?.let { "%.1f / 10".format(locale, it) } ?: "–", Modifier.weight(1f))
        }

        ChartTitle(stringResource(R.string.chart_time_week))
        BarChart(
            values = st.weeks.map { it.seconds },
            labels = st.weeks.map { it.monday.format(DateTimeFormatter.ofPattern("dd/MM")) },
            valueText = { if (it == 0) "" else "%.1f".format(locale, it / 3600.0) },
        )
        // Sur une période courte (2 mois ou moins), des barres par mois n'apprennent rien : séances par semaine.
        if (st.months.size <= 2) {
            ChartTitle(stringResource(R.string.chart_sessions_week))
            BarChart(
                values = st.weeks.map { it.sessions },
                labels = st.weeks.map { it.monday.format(DateTimeFormatter.ofPattern("dd/MM")) },
                valueText = { if (it == 0) "" else "$it" },
            )
        } else {
            ChartTitle(stringResource(R.string.chart_sessions_month))
            BarChart(
                values = st.months.map { it.sessions },
                labels = st.months.map { it.month.format(DateTimeFormatter.ofPattern("LLL", locale)) },
                valueText = { if (it == 0) "" else "$it" },
            )
        }
        ChartTitle(stringResource(R.string.chart_zones))
        val zoneMax = (st.zones.values.maxOrNull() ?: 0).coerceAtLeast(1)
        val zoneTotal = st.zones.values.sum()
        Zone.entries.forEach { z -> HBar(z.text(), st.zones[z] ?: 0, zoneMax, zoneTotal) }
        if (st.equipment.isNotEmpty()) {
            ChartTitle(stringResource(R.string.chart_equipment))
            val eqMax = st.equipment.values.max().coerceAtLeast(1)
            val eqTotal = st.equipment.values.sum()
            st.equipment.forEach { (c, n) -> HBar(c.text(), n, eqMax, eqTotal) }
        }
        if (st.patterns.values.any { it > 0 }) {
            ChartTitle(stringResource(R.string.chart_patterns))
            val pMax = st.patterns.values.max().coerceAtLeast(1)
            // Pas de % : un exercice à deux patterns compte deux fois.
            st.patterns.forEach { (p, n) -> HBar(p.displayName, n, pMax) }
            // Équilibre tirage / poussée (principe 3 : autant de tirage que de poussée).
            val pulls = (st.patterns[Pattern.PULL_H] ?: 0) + (st.patterns[Pattern.PULL_V] ?: 0)
            val pushes = (st.patterns[Pattern.PUSH_H] ?: 0) + (st.patterns[Pattern.PUSH_V] ?: 0)
            if (pulls + pushes > 0) {
                Spacer(Modifier.height(8.dp))
                Text(
                    if (pushes == 0) stringResource(R.string.pull_push_no_push, pulls)
                    else stringResource(R.string.pull_push_ratio, pulls, pushes, "%.1f".format(pulls.toDouble() / pushes)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(stringResource(R.string.pull_push_help), style = MaterialTheme.typography.bodySmall, color = TextMuted)
            }
        }
        if (st.most.isNotEmpty()) {
            ChartTitle(stringResource(R.string.most_drawn))
            val topMax = st.most.first().second
            st.most.forEach { (name, count) -> HBar(name, count, topMax) }
        }
        if (st.least.isNotEmpty()) {
            ChartTitle(stringResource(R.string.least_drawn))
            st.least.forEach { (name, count) ->
                Row(Modifier.padding(top = 6.dp)) {
                    Text(name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    Text("$count", color = TextMuted, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun ChartTitle(text: String) {
    Spacer(Modifier.height(20.dp))
    Text(text, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
    Spacer(Modifier.height(8.dp))
}

/**
 * Barres verticales dessinées dans un seul Canvas : valeur au-dessus de chaque barre, date dessous,
 * ligne de base commune. Rien n'est rogné, même avec une grande taille de police système.
 */
@Composable
private fun BarChart(values: List<Int>, labels: List<String>, valueText: (Int) -> String) {
    if (values.isEmpty()) return
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    val measurer = rememberTextMeasurer()
    val accent = Accent
    val baseline = MaterialTheme.colorScheme.outlineVariant
    val valueStyle = UiTextStyle(fontSize = 11.sp, color = TextMuted, fontWeight = FontWeight.Medium)
    val labelStyle = UiTextStyle(fontSize = 10.sp, color = TextMuted)
    val density = LocalDensity.current
    val valueH = with(density) { measurer.measure("0", valueStyle).size.height.toDp() }
    val labelH = with(density) { measurer.measure("0", labelStyle).size.height.toDp() }
    val showValues = values.size <= 14
    val barsH = 96.dp
    Canvas(
        Modifier
            .fillMaxWidth()
            .height((if (showValues) valueH + 4.dp else 0.dp) + barsH + 6.dp + labelH)
    ) {
        val n = values.size
        val gap = (if (n > 14) 3.dp else 8.dp).toPx()
        val slot = (size.width - gap * (n - 1)) / n
        val barW = minOf(slot, 40.dp.toPx())
        val top = if (showValues) valueH.toPx() + 4.dp.toPx() else 0f
        val bottom = top + barsH.toPx()
        val radius = minOf(6.dp.toPx(), barW / 2)
        // Étiquettes une sur deux (ou moins) quand il y a beaucoup de barres.
        val step = when {
            n > 14 -> 4
            n > 7 -> 2
            else -> 1
        }
        drawLine(baseline, Offset(0f, bottom), Offset(size.width, bottom), strokeWidth = 1.dp.toPx())
        values.forEachIndexed { i, v ->
            val cx = i * (slot + gap) + slot / 2
            if (v > 0) {
                val h = maxOf(barsH.toPx() * v / max, 3.dp.toPx())
                val path = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = cx - barW / 2, top = bottom - h, right = cx + barW / 2, bottom = bottom,
                            topLeftCornerRadius = CornerRadius(radius), topRightCornerRadius = CornerRadius(radius),
                        )
                    )
                }
                drawPath(path, accent)
                if (showValues) {
                    val t = measurer.measure(valueText(v), valueStyle)
                    drawText(t, topLeft = Offset(cx - t.size.width / 2f, bottom - h - 4.dp.toPx() - t.size.height))
                }
            }
            // Comptées depuis la fin : la semaine (ou le mois) en cours a toujours son étiquette.
            if ((n - 1 - i) % step == 0) {
                val t = measurer.measure(labels[i], labelStyle)
                val x = (cx - t.size.width / 2f).coerceIn(0f, size.width - t.size.width)
                drawText(t, topLeft = Offset(x, bottom + 6.dp.toPx()))
            }
        }
    }
}

/** Barre horizontale : libellé, valeur (et part du total si [total] > 0), longueur proportionnelle. */
@Composable
private fun HBar(label: String, value: Int, max: Int, total: Int = 0) {
    Column(Modifier.padding(top = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Text("$value", fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium)
            if (total > 0) {
                Text(
                    "  ${(100.0 * value / total).roundToInt()} %",
                    color = TextMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(SoftGrey)) {
            if (value > 0) {
                Box(
                    Modifier
                        .fillMaxWidth(value.toFloat() / max)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Accent)
                )
            }
        }
    }
}

/** Chiffre clé dans une tuile teintée. */
@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(SoftGrey)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(value, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, color = Accent, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, color = TextMuted, fontSize = 12.sp, maxLines = 2)
    }
}
