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
            val planned = (plan.force + plan.blockExercises).map { it.exercise }
                .filter { !it.category.isRoutine }
                .distinctBy { it.id }
            val skipped = planned.filter { it.id !in doneIds }
            // Un exercice fait mais absent du plan (plan modifié depuis) reste compté comme fait.
            val extra = doneIds.count { id -> planned.none { it.id == id } }
            return SessionReview(planned.size + extra, doneIds.size, skipped)
        }
    }
}
