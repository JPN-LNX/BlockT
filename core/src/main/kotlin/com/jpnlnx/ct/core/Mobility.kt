package com.jpnlnx.ct.core

import kotlin.random.Random

/**
 * Format Mobilité : séance douce faite des exercices tagués « mob ». Première moitié du temps : mobilité articulaire
 * (onglet Échauffement), [SessionSettings.effortSec] par exercice ; seconde moitié : étirements (onglet Retour au
 * calme), [STRETCH_SEC] chacun, de chaque côté s'il est unilatéral. Transition réglée entre deux exercices, pas de
 * pause. Zones cochées en boucle, dans l'ordre haut, bas, core, full body. Ni échauffement, ni retour au calme en
 * plus, ni bloc force, ni niveaux.
 */
object Mobility {
    const val STRETCH_SEC = 45
    /** Étirement gardé pour la fin de la séance quand il est tagué « mob ». */
    const val FINAL_STRETCH = "Savasana Breathing"

    /** Durée d'un exercice de la séance. */
    fun seconds(e: Exercise, s: SessionSettings): Int =
        if (e.category == Category.COOLDOWN) STRETCH_SEC * (if (e.unilateral) 2 else 1) else s.effortSec

    /** Temps de la partie mobilité articulaire : la moitié de la durée totale. */
    fun dynamicBudget(s: SessionSettings): Int = s.totalMinutes * 60 / 2

    /** Nombre d'exercices estimé (étirements unilatéraux comptés simples), pour l'accueil. */
    fun estimatedCount(s: SessionSettings): Int {
        val total = s.totalMinutes * 60 - Timeline.GET_READY_SEC
        val dyn = (dynamicBudget(s) + s.transitionSec) / (s.effortSec + s.transitionSec).coerceAtLeast(1)
        val rest = total - dyn * (s.effortSec + s.transitionSec)
        return (dyn + (rest + s.transitionSec) / (STRETCH_SEC + s.transitionSec)).coerceAtLeast(1)
    }

    internal class Generator(private val random: Random) {
        fun plan(library: List<Exercise>, s: SessionSettings, rotation: Rotation): WorkoutPlan {
            val pool = library.filter { it.mob && it.category.isRoutine && it.availableWith(s.selected) && !it.excluded }
            val zones = s.activeZones
            val total = s.totalMinutes * 60 - Timeline.GET_READY_SEC
            val gap = s.transitionSec
            val dynamic = draw(pool.filter { it.category == Category.WARMUP }, zones, rotation, dynamicBudget(s), s)
            val used = dynamic.sumOf { Mobility.seconds(it, s) + gap }
            val stretchPool = pool.filter { it.category == Category.COOLDOWN }
            val final = stretchPool.firstOrNull { Exercise.nameKey(it.name) == Exercise.nameKey(FINAL_STRETCH) }
            val finalSec = final?.let { Mobility.seconds(it, s) + gap } ?: 0
            val stretches = draw(stretchPool.filter { it != final }, zones, rotation, total - used - finalSec, s) +
                listOfNotNull(final?.takeIf { used + finalSec <= total + gap })
            fun planned(list: List<Exercise>) = list.map {
                PlannedExercise(it, Equipment.BODYWEIGHT, it.zone, hardSlot = false, level = it.level)
            }
            return WorkoutPlan(
                settings = s,
                warmup = emptyList(),
                blocks = listOf(planned(dynamic), planned(stretches)).filter { it.isNotEmpty() },
            )
        }

        /**
         * Exercices qui tiennent dans [budget] (dernière transition comprise), zones cochées en boucle, les plus
         * anciens d'abord (séance précédente du même format écartée tant qu'il reste d'autres choix), sans répétition.
         */
        private fun draw(list: List<Exercise>, zones: List<Zone>, rotation: Rotation, budget: Int, s: SessionSettings): List<Exercise> {
            val ordered = list.distinctBy { it.key }.shuffled(random)
                .sortedWith(compareBy({ it.id in rotation.recentIds }, { rotation.lastDone[it.id] ?: Long.MIN_VALUE }))
                .toMutableList()
            val picked = mutableListOf<Exercise>()
            var used = 0
            var i = 0
            while (ordered.isNotEmpty()) {
                val zone = zones[i % zones.size]
                val fits = ordered.filter { used + Mobility.seconds(it, s) + s.transitionSec <= budget + s.transitionSec }
                val e = fits.firstOrNull { it.zone == zone } ?: fits.firstOrNull { it.zone in zones } ?: fits.firstOrNull() ?: break
                picked += e
                ordered -= e
                used += Mobility.seconds(e, s) + s.transitionSec
                i++
            }
            return picked
        }
    }
}
