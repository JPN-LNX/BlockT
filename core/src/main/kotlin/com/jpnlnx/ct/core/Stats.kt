package com.jpnlnx.ct.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

data class SessionSummary(val startedAt: Long, val activeSec: Int, val exerciseNames: List<String>)

data class WeekCount(val monday: LocalDate, val sessions: Int, val seconds: Int)

data class Stats(
    val weekSec: Int,
    val monthSec: Int,
    /** Les 8 dernières semaines, de la plus ancienne à la semaine en cours. */
    val weeks: List<WeekCount>,
    /** Semaines consécutives où l'objectif est atteint, jusqu'à la semaine en cours (ou la précédente). */
    val streakWeeks: Int,
    val top: List<Pair<String, Int>>,
) {
    companion object {
        /** [goal] : séances par semaine pour qu'une semaine compte dans la série. */
        fun compute(sessions: List<SessionSummary>, now: Instant, zone: ZoneId = ZoneId.systemDefault(), weeksShown: Int = 8, goal: Int = 1): Stats {
            val today = now.atZone(zone).toLocalDate()
            fun day(s: SessionSummary) = Instant.ofEpochMilli(s.startedAt).atZone(zone).toLocalDate()
            fun monday(d: LocalDate) = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val thisMonday = monday(today)
            val byWeek = sessions.groupBy { monday(day(it)) }

            val weekSec = byWeek[thisMonday].orEmpty().sumOf { it.activeSec }
            val monthSec = sessions.filter { val d = day(it); d.year == today.year && d.month == today.month }.sumOf { it.activeSec }
            val weeks = (weeksShown - 1 downTo 0).map { k ->
                val m = thisMonday.minusWeeks(k.toLong())
                val list = byWeek[m].orEmpty()
                WeekCount(m, list.size, list.sumOf { it.activeSec })
            }
            fun reached(m: LocalDate) = byWeek[m].orEmpty().size >= goal.coerceAtLeast(1)
            var cursor = if (reached(thisMonday)) thisMonday else thisMonday.minusWeeks(1)
            var streak = 0
            while (reached(cursor)) {
                streak++
                cursor = cursor.minusWeeks(1)
            }
            val top = sessions.flatMap { it.exerciseNames }
                .groupingBy { it }.eachCount()
                .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .take(10).map { it.key to it.value }
            return Stats(weekSec, monthSec, weeks, streak, top)
        }
    }
}

/** Période des statistiques. */
enum class StatsPeriod(val weeks: Long?) { WEEKS_4(4), MONTHS_3(13), ALL(null) }

/** Séance pour les statistiques : exercices réalisés (une fois chacun) et effort ressenti. */
data class SessionRecord(
    val startedAt: Long,
    val activeSec: Int,
    val exercises: List<Exercise>,
    val rpe: Int? = null,
)

data class MonthCount(val month: YearMonth, val sessions: Int)

/** Statistiques d'une période. */
data class Insights(
    val sessions: Int,
    val totalSec: Int,
    /** Temps moyen par semaine sur la période (semaines écoulées). */
    val weeklyAverageSec: Int,
    /** Temps par semaine, de la plus ancienne à la semaine en cours. */
    val weeks: List<WeekCount>,
    val months: List<MonthCount>,
    /** Exercices réalisés par zone et par catégorie de matériel. */
    val zones: Map<Zone, Int>,
    val equipment: Map<Category, Int>,
    /**
     * Exercices réalisés par pattern, dans l'ordre de l'enum, NONE en dernier (exercices sans pattern).
     * Un exercice à deux patterns compte pour chacun. Les patterns viennent de la bibliothèque actuelle
     * quand l'exercice y est encore, sinon de la séance enregistrée.
     */
    val patterns: Map<Pattern, Int> = emptyMap(),
    val averageRpe: Double?,
    val most: List<Pair<String, Int>>,
    /** Exercices de la bibliothèque les moins tirés (jamais tirés compris). */
    val least: List<Pair<String, Int>>,
) {
    companion object {
        /** Semaines affichées au plus « depuis le début ». */
        const val MAX_WEEKS = 26
        const val MAX_MONTHS = 24

        fun compute(
            all: List<SessionRecord>,
            library: List<Exercise>,
            period: StatsPeriod,
            now: Instant,
            zone: ZoneId = ZoneId.systemDefault(),
        ): Insights {
            val today = now.atZone(zone).toLocalDate()
            fun day(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
            fun monday(d: LocalDate) = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val thisMonday = monday(today)
            val firstMonday = when (val w = period.weeks) {
                null -> all.minOfOrNull { monday(day(it.startedAt)) } ?: thisMonday
                else -> thisMonday.minusWeeks(w - 1)
            }
            val sessions = all.filter { !day(it.startedAt).isBefore(firstMonday) }
            val byWeek = sessions.groupBy { monday(day(it.startedAt)) }
            val weekCount = (java.time.temporal.ChronoUnit.WEEKS.between(firstMonday, thisMonday) + 1).toInt()
            val shownWeeks = minOf(weekCount, MAX_WEEKS)
            val weeks = (shownWeeks - 1 downTo 0).map { k ->
                val m = thisMonday.minusWeeks(k.toLong())
                val list = byWeek[m].orEmpty()
                WeekCount(m, list.size, list.sumOf { it.activeSec })
            }
            val firstMonth = YearMonth.from(firstMonday)
            val thisMonth = YearMonth.from(today)
            val byMonth = sessions.groupBy { YearMonth.from(day(it.startedAt)) }
            val months = generateSequence(thisMonth) { it.minusMonths(1) }
                .takeWhile { !it.isBefore(firstMonth) }
                .take(MAX_MONTHS)
                .toList().reversed()
                .map { MonthCount(it, byMonth[it].orEmpty().size) }
            val done = sessions.flatMap { s -> s.exercises.filter { !it.category.isRoutine }.distinctBy { it.key } }
            val counts = done.groupingBy { it.name }.eachCount()
            val most = counts.entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                .take(10).map { it.key to it.value }
            val byKey = done.groupingBy { it.key }.eachCount()
            val least = library.filter { !it.category.isRoutine && !it.excluded }.distinctBy { it.key }
                .map { it.name to (byKey[it.key] ?: 0) }
                .sortedWith(compareBy<Pair<String, Int>> { it.second }.thenBy { it.first })
                .take(10)
            val libByKey = library.associateBy { it.key }
            fun patternsOf(e: Exercise) = (libByKey[e.key] ?: e).let { listOf(it.pattern, it.pattern2) }
                .filter { it != Pattern.NONE }.distinct()
            val patternLists = done.map { patternsOf(it) }
            val patterns = Pattern.entries.associateWith { p ->
                if (p == Pattern.NONE) patternLists.count { it.isEmpty() } else patternLists.count { p in it }
            }
            val rpes = sessions.mapNotNull { it.rpe?.takeIf { r -> r in 1..10 } }
            val total = sessions.sumOf { it.activeSec }
            return Insights(
                sessions = sessions.size,
                totalSec = total,
                weeklyAverageSec = total / weekCount.coerceAtLeast(1),
                weeks = weeks,
                months = months,
                zones = Zone.entries.associateWith { z -> done.count { it.zone == z } },
                equipment = Category.entries.filter { !it.isRoutine }.associateWith { c -> done.count { it.category == c } }
                    .filterValues { it > 0 },
                patterns = patterns,
                averageRpe = if (rpes.isEmpty()) null else rpes.average(),
                most = most,
                least = least,
            )
        }
    }
}
