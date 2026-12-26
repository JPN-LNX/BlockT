package com.jpnlnx.ct.core

/**
 * Bilan d'une séance enregistrée pour le Suivi : exercices faits sur exercices prévus, et les exercices prévus qui
 * n'ont pas été faits (passés avec « Suivant » ou laissés par un arrêt). Échauffement et retour au calme exclus,
 * comme dans le compte des exercices réalisés ; un exercice qui revient plusieurs fois (Tabata, EMOM…) compte une fois.
 */
data class SessionReview(val planned: Int, val done: Int, val skipped: List<Exercise>) {
    companion object {
        fun of(plan: WorkoutPlan?, done: List<Exercise>): SessionReview {
            val doneIds = done.filter { !it.category.isRoutine }.map { it.id }.toSet()
            if (plan == null) return SessionReview(doneIds.size, doneIds.size, emptyList())
            val planned = plan.mainExercises.map { it.exercise }
                .filter { !it.category.isRoutine }
                .distinctBy { it.id }
            val skipped = planned.filter { it.id !in doneIds }
            // Un exercice fait mais absent du plan (plan modifié depuis) reste compté comme fait.
            val extra = doneIds.count { id -> planned.none { it.id == id } }
            return SessionReview(planned.size + extra, doneIds.size, skipped)
        }
    }
}

/**
 * Complétude d'une séance enregistrée, en pourcentage. Une séance menée à son terme vaut 100 %. Une séance arrêtée
 * vaut son temps réel d'entraînement (pauses manuelles exclues) rapporté à la durée prévue du plan, plafonné à 99 % ;
 * sans plan lisible, les exercices faits sur les exercices prévus. Seules les séances d'au moins [MIN_PERCENT] %
 * apparaissent dans le calendrier et comptent dans les statistiques ; les autres restent dans l'historique enregistré
 * (sauvegarde, export CSV) sans être supprimées.
 */
object Completion {
    const val MIN_PERCENT = 75

    fun percent(plan: WorkoutPlan?, activeSec: Int, completed: Boolean, done: List<Exercise>): Int {
        if (completed) return 100
        val plannedSec = plan?.let { runCatching { Timeline.totalSeconds(Timeline.build(it)) }.getOrNull() } ?: 0
        val ratio = if (plannedSec > 0) {
            activeSec.toDouble() / plannedSec
        } else {
            val review = SessionReview.of(plan, done)
            if (review.planned > 0) review.done.toDouble() / review.planned else 0.0
        }
        return kotlin.math.floor(ratio * 100 + 0.5).toInt().coerceIn(0, 99)
    }

    fun counts(percent: Int) = percent >= MIN_PERCENT
}
