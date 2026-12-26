package com.jpnlnx.ct.core

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** Passage d'une semaine du programme à la suivante. */
@Serializable
enum class ProgramAdvance {
    /** Chaque lundi, quoi qu'il arrive. */
    CALENDAR,
    /** Chaque lundi, sauf si moins de la moitié de l'objectif hebdomadaire a été fait : la semaine est répétée. */
    CALENDAR_REPEAT,
    /** À la main, avec le bouton « Semaine suivante ». */
    MANUAL,
}

/**
 * Programme : cycle de [weeks] semaines (4 à 6), la dernière en deload, puis il recommence. Les temps (effort,
 * transition, pause) ne changent jamais : la progression passe par les niveaux de la pyramide.
 */
@Serializable
data class ProgramConfig(
    val enabled: Boolean = false,
    val weeks: Int = Program.DEFAULT_WEEKS,
    /** Jour (epochDay) du lundi de la semaine 1. */
    val startDay: Long = 0,
    val advance: ProgramAdvance = ProgramAdvance.CALENDAR_REPEAT,
    /** Semaine choisie à la main (mode [ProgramAdvance.MANUAL]). */
    val manualWeek: Int = 1,
    /** Progression des niveaux (progressive overload), facultative : désactivée, seul le deload s'applique. */
    val progression: Boolean = true,
) {
    val cycleWeeks: Int get() = weeks.coerceIn(Program.MIN_WEEKS, Program.MAX_WEEKS)
}

/** Semaine du programme appliquée à une séance (enregistrée avec ses réglages). */
@Serializable
data class ProgramWeek(val week: Int, val weeks: Int, val progression: Boolean = true) {
    /** Dernière semaine du cycle : deload. */
    val deload: Boolean get() = week >= weeks

    /**
     * Décalage des niveaux de la pyramide : 0 la semaine 1 (pyramide habituelle), puis il monte régulièrement
     * jusqu'à +1 la dernière semaine avant le deload. Deload : 0, avec le niveau 4 retiré. Sans progression : 0.
     */
    val levelShift: Double get() {
        val training = weeks - 1
        return if (!progression || deload || training <= 1) 0.0 else (week - 1).toDouble() / (training - 1)
    }

    /** Niveau le plus haut de la semaine : 3 en deload, 4 sinon. */
    val maxLevel: Int get() = if (deload) 3 else 4
}

object Program {
    const val MIN_WEEKS = 4
    const val MAX_WEEKS = 6
    const val DEFAULT_WEEKS = 5
    /** Deload : la durée totale baisse d'environ 30 %. */
    const val DELOAD_RATIO = 0.7

    fun monday(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Programme démarré aujourd'hui : semaine 1 depuis le lundi de cette semaine. */
    fun start(config: ProgramConfig, today: LocalDate): ProgramConfig =
        config.copy(startDay = monday(today).toEpochDay(), manualWeek = 1)

    /**
     * Semaine en cours (null si le programme est désactivé). [sessionDays] : jours (epochDay) des séances faites,
     * utiles au mode « sauf semaine ratée » ; [weeklyGoal] : séances prévues par semaine.
     */
    fun week(config: ProgramConfig, today: LocalDate, sessionDays: Collection<Long> = emptyList(), weeklyGoal: Int = 3): ProgramWeek? {
        if (!config.enabled) return null
        val n = config.cycleWeeks
        val thisMonday = monday(today).toEpochDay()
        val start = config.startDay.coerceAtMost(thisMonday)
        val elapsed = ((thisMonday - start) / 7).toInt()
        val w = when (config.advance) {
            ProgramAdvance.MANUAL -> config.manualWeek.coerceIn(1, n)
            ProgramAdvance.CALENDAR -> elapsed % n + 1
            ProgramAdvance.CALENDAR_REPEAT -> {
                val needed = (weeklyGoal.coerceAtLeast(1) + 1) / 2
                val byWeek = sessionDays.filter { it >= start }.groupingBy { (it - start) / 7 }.eachCount()
                var cur = 1
                for (k in 0 until elapsed) if ((byWeek[k.toLong()] ?: 0) >= needed) cur = cur % n + 1
                cur
            }
        }
        return ProgramWeek(w, n, config.progression)
    }

    /**
     * Réglages de la séance pour la semaine [week]. Les temps ne changent pas. Deload : durée totale × 0,7
     * (arrondie à 5 min, au moins 10 min) et bloc force désactivé. La semaine est gardée dans les réglages.
     */
    fun apply(settings: SessionSettings, week: ProgramWeek?): SessionSettings {
        if (week == null) return settings.copy(program = null)
        val s = settings.copy(program = week)
        if (!week.deload) return s
        val minutes = (((settings.totalMinutes * DELOAD_RATIO) / 5).roundToInt() * 5).coerceAtLeast(10).coerceAtMost(settings.totalMinutes)
        return s.copy(totalMinutes = minutes, forceEnabled = false, finisher = false)
    }

    /**
     * Niveaux de la pyramide décalés de [shift] (0 à 1) et plafonnés à [maxLevel]. La partie entière monte tous les
     * blocs ; la partie décimale monte d'un niveau cette proportion des blocs, les plus hauts d'abord (le sommet
     * de la pyramide, puis ses voisins). Le niveau reste entre 1 et [maxLevel].
     */
    fun shiftLevels(levels: List<Int>, shift: Double, maxLevel: Int = 4): List<Int> {
        if (levels.isEmpty()) return levels
        val whole = floor(shift).toInt()
        val extra = ((shift - whole) * levels.size).roundToInt()
        val center = (levels.size - 1) / 2.0
        val raised = levels.indices
            .sortedWith(compareByDescending<Int> { levels[it] }.thenBy { abs(it - center) })
            .take(extra).toSet()
        return levels.mapIndexed { i, l -> (l + whole + if (i in raised) 1 else 0).coerceIn(1, maxLevel) }
    }

    /** Même décalage pour des niveaux visés en intervalle (tours du Movement Pattern). */
    fun shiftRanges(levels: List<IntRange>, shift: Double, maxLevel: Int = 4): List<IntRange> {
        val firsts = shiftLevels(levels.map { it.first }, shift, maxLevel)
        return levels.mapIndexed { i, r ->
            val d = firsts[i] - r.first
            firsts[i]..(r.last + d).coerceIn(firsts[i], maxLevel)
        }
    }
}
