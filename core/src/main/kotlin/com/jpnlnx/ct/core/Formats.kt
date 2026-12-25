package com.jpnlnx.ct.core

/**
 * Formats de séance autres que le circuit. Les exercices sont tirés comme ceux du circuit (blocs haut, bas,
 * core, full body, matériel coché, rotation) ; seul l'enchaînement change.
 */
object Formats {
    const val TABATA_ROUNDS = 8
    const val TABATA_WORK = 20
    const val TABATA_REST = 10
    /** Repos entre deux exercices Tabata. */
    const val TABATA_BREAK = 60

    const val EMOM_MINUTE = 60
    /** Dans chaque minute d'EMOM : effort, puis récupération jusqu'à la minute suivante. */
    const val EMOM_WORK = 40
    const val EMOM_REST = EMOM_MINUTE - EMOM_WORK
    /** Passages des 4 exercices d'un bloc EMOM (12 minutes). */
    const val EMOM_ROUNDS = 3

    /** Passages des 4 exercices d'un bloc HIIT. */
    const val HIIT_ROUNDS = 2

    /** Durées des 8 efforts d'une pyramide (2 blocs de 4 exercices). */
    val PYRAMID_STEPS = listOf(20, 30, 40, 50, 50, 40, 30, 20)

    const val AMRAP_MIN = 5
    const val AMRAP_MAX = 20

    /** Un exercice Tabata : 8 × 20 s d'effort et 7 × 10 s de repos (3 min 50). */
    val tabataSeconds: Int get() = TABATA_ROUNDS * TABATA_WORK + (TABATA_ROUNDS - 1) * TABATA_REST

    /** Séparation entre deux blocs AMRAP ou For Time : la pause réglée, ou à défaut une courte transition. */
    fun between(s: SessionSettings): Int = if (s.pauseSec > 0) s.pauseSec else maxOf(s.transitionSec, Timeline.GET_READY_SEC)

    /** Durée d'un bloc HIIT : 8 efforts et 7 récupérations (effort et transition réglés). */
    fun hiitBlockSeconds(s: SessionSettings): Int {
        val n = SessionGenerator.BLOCK_SIZE * HIIT_ROUNDS
        return n * s.effortSec + (n - 1) * s.transitionSec
    }

    /** Séparation entre deux blocs HIIT : la pause réglée, ou à défaut une récupération. */
    fun hiitBetween(s: SessionSettings): Int = if (s.pauseSec > 0) s.pauseSec else s.transitionSec

    /** Durée d'une pyramide (8 efforts et 7 transitions). */
    fun pyramidSeconds(s: SessionSettings): Int = PYRAMID_STEPS.sum() + (PYRAMID_STEPS.size - 1) * s.transitionSec

    /**
     * Nombre d'exercices à tirer pour la partie principale d'un format autre que le circuit, dans [availableSec].
     * Au moins un bloc (ou un exercice en Tabata).
     */
    fun exerciseCount(s: SessionSettings, availableSec: Int): Int = when (s.format) {
        WorkoutFormat.CIRCUIT, WorkoutFormat.ENDURANCE -> error("circuit : voir SessionGenerator.blockCount")
        WorkoutFormat.TABATA -> ((availableSec + TABATA_BREAK) / (tabataSeconds + TABATA_BREAK)).coerceAtLeast(1)
        WorkoutFormat.EMOM -> {
            // La récupération de chaque minute sépare déjà les blocs : pas de pause sans pause réglée.
            val block = SessionGenerator.BLOCK_SIZE * EMOM_ROUNDS * EMOM_MINUTE
            SessionGenerator.BLOCK_SIZE * ((availableSec + s.pauseSec) / (block + s.pauseSec)).coerceAtLeast(1)
        }
        WorkoutFormat.MOBILITY -> Mobility.estimatedCount(s)
        WorkoutFormat.FOR_TIME -> {
            val gap = between(s)
            SessionGenerator.BLOCK_SIZE * ((availableSec + gap) / (ForTime.CAP_SEC + gap)).coerceAtLeast(1)
        }
        WorkoutFormat.HIIT -> {
            val gap = hiitBetween(s)
            SessionGenerator.BLOCK_SIZE * ((availableSec + gap) / (hiitBlockSeconds(s) + gap).coerceAtLeast(1)).coerceAtLeast(1)
        }
        WorkoutFormat.AMRAP -> {
            val block = s.amrapMinutes.coerceIn(AMRAP_MIN, AMRAP_MAX) * 60
            SessionGenerator.BLOCK_SIZE * ((availableSec + between(s)) / (block + between(s))).coerceAtLeast(1)
        }
        WorkoutFormat.PYRAMID -> {
            val gap = if (s.pauseSec > 0) s.pauseSec else s.transitionSec
            PYRAMID_STEPS.size * ((availableSec + gap) / (pyramidSeconds(s) + gap)).coerceAtLeast(1)
        }
    }
}
