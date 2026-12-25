package com.jpnlnx.ct.core

/** Matériel à sortir avant une séance. */
enum class GearItem { DUMBBELLS, KETTLEBELL, PULLUP_BAR, BAND, STRAPS }

/** Liste du matériel à préparer, affichée en tête de l'aperçu, et hauteur de départ des sangles. */
data class Gear(val items: List<GearItem>, val firstStraps: StrapHeight = StrapHeight.NONE) {
    companion object {
        private val DUMBBELL = Regex("^Dumbbells?\\b", RegexOption.IGNORE_CASE)
        private val KETTLEBELL = Regex("^Kettlebells?\\b", RegexOption.IGNORE_CASE)
        private val BAR = Regex("^Bar\\b", RegexOption.IGNORE_CASE)
        private val BAND = Regex("^(Bar )?Band\\b", RegexOption.IGNORE_CASE)
        private val STRAPS = Regex("^(Suspensions?|TRX)\\b", RegexOption.IGNORE_CASE)

        /** Matériel d'un exercice, d'après sa catégorie et le début de son nom. */
        fun of(e: Exercise): Set<GearItem> = buildSet {
            val n = e.name.trim()
            if (DUMBBELL.containsMatchIn(n)) add(GearItem.DUMBBELLS)
            if (KETTLEBELL.containsMatchIn(n)) add(GearItem.KETTLEBELL)
            if (e.category == Category.BAR || BAR.containsMatchIn(n)) add(GearItem.PULLUP_BAR)
            if (e.category == Category.BAND || BAND.containsMatchIn(n)) add(GearItem.BAND)
            if (e.category == Category.STRAPS || STRAPS.containsMatchIn(n)) add(GearItem.STRAPS)
        }

        /** Tout le matériel de la séance (échauffement, bloc force, partie principale, retour au calme), dans l'ordre de [GearItem]. */
        fun of(plan: WorkoutPlan): Gear {
            val all = plan.warmup + plan.force.map { it.exercise } + plan.blockExercises.map { it.exercise } + plan.cooldown
            val items = all.flatMap { of(it) }.toSet()
            val first = all.firstOrNull { GearItem.STRAPS in of(it) && it.height != StrapHeight.NONE }?.height ?: StrapHeight.NONE
            return Gear(GearItem.entries.filter { it in items }, if (GearItem.STRAPS in items) first else StrapHeight.NONE)
        }
    }
}
