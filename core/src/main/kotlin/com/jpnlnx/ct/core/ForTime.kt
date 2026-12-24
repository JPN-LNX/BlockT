package com.jpnlnx.ct.core

/**
 * Format For Time : chaque bloc de 4 exercices est fait [ROUNDS] fois le plus vite possible, avec un plafond de
 * [CAP_MIN] minutes, puis la pause réglée. L'appli reste au temps : chaque exercice a un objectif standard
 * ([target]) et l'utilisateur appuie sur « Fait » pour passer au suivant ; un gainage ou un porté est chronométré
 * et passe tout seul au suivant.
 */
object ForTime {
    const val ROUNDS = 3
    const val CAP_MIN = 10
    const val CAP_SEC = CAP_MIN * 60
    const val EASY_REPS = 12
    const val HARD_REPS = 8
    const val HOLD_SEC = 30

    private val HOLD_WORDS = Regex("\\b(plank|planks|hold|holds|wall sit|hollow|hang|l-sit|carry|carries|static|planche lean|crow pose)\\b", RegexOption.IGNORE_CASE)
    private val MOVING_WORDS = Regex("\\b(to|jacks?|taps?|push-?ups?|rows?|reach|kicks?|swings?|rotations?|twists?|dips?|jumps?|walk-?outs?|roll-?ups?|raises?|pull-?ups?|chin-?ups?|lifts?|circles?|swimmers?|climbers?|press|pulls?)\\b", RegexOption.IGNORE_CASE)

    /** Objectif d'un exercice : des répétitions, ou des secondes pour un gainage ou un porté. */
    data class Target(val reps: Int = 0, val seconds: Int = 0, val perSide: Boolean = false) {
        val timed: Boolean get() = seconds > 0
    }

    /** Gainage ou porté : tenu ou porté plutôt que répété. */
    fun isHold(e: Exercise): Boolean =
        e.pattern == Pattern.CARRY || e.pattern2 == Pattern.CARRY ||
            (HOLD_WORDS.containsMatchIn(e.name) && !MOVING_WORDS.containsMatchIn(e.name))

    /** 12 répétitions pour un exercice facile (1-2), 8 pour un difficile (3-4), 30 s pour un gainage ou un porté. */
    fun target(e: Exercise): Target = when {
        isHold(e) -> Target(seconds = HOLD_SEC * (if (e.unilateral) 2 else 1), perSide = e.unilateral)
        else -> Target(reps = if (e.isHard) HARD_REPS else EASY_REPS, perSide = e.unilateral)
    }

    /** Étapes d'un bloc : ses exercices, [ROUNDS] fois de suite. */
    fun steps(group: List<Exercise>): List<Exercise> = List(group.size * ROUNDS) { group[it % group.size] }

    /** Annonce d'une étape. */
    fun announce(e: Exercise, ph: Phrases): String = target(e).let { t ->
        if (t.timed) ph.hold(e.name, t.seconds) else ph.reps(e.name, t.reps, t.perSide)
    }

    /**
     * Résultat d'un bloc pour l'historique : le temps en secondes s'il est fini, sinon le nombre d'étapes faites
     * en négatif (plafond atteint). [encode] / [decode] : « 312,-9 ».
     */
    fun encode(results: List<Int>): String = results.joinToString(",")
    fun decode(text: String?): List<Int> = text?.split(',')?.mapNotNull { it.trim().toIntOrNull() }.orEmpty()
}
