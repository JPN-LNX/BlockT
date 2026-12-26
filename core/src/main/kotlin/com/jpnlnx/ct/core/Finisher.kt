package com.jpnlnx.ct.core

/**
 * Finisher (option du format Circuit, décochée par défaut) : après le dernier bloc, un Tabata de 4 min sur un seul
 * exercice (8 tours de 20 s d'effort et 10 s de repos), puis le retour au calme. Son temps est pris sur le circuit.
 */
object Finisher {
    /** Durée du Tabata : 8 efforts de 20 s et 7 repos de 10 s. */
    const val WORK_SEC = Formats.TABATA_ROUNDS * Formats.TABATA_WORK + (Formats.TABATA_ROUNDS - 1) * Formats.TABATA_REST

    /** Temps entre le dernier bloc et le finisher : la pause entre blocs, ou à défaut la transition (10 s au moins). */
    fun leadInSec(s: SessionSettings): Int = if (s.pauseSec > 0) s.pauseSec else maxOf(s.transitionSec, Timeline.GET_READY_SEC)

    /** Temps réservé au finisher dans la séance (0 sans finisher). */
    fun seconds(s: SessionSettings): Int = if (s.finisherActive) leadInSec(s) + WORK_SEC else 0
}

/** Places verrouillées dans l'aperçu : gardées quand on régénère la séance. */
data class Locks(
    val force: Set<Int> = emptySet(),
    /** (bloc, place dans le bloc). */
    val blocks: Set<Pair<Int, Int>> = emptySet(),
    val finisher: Boolean = false,
) {
    fun isEmpty() = force.isEmpty() && blocks.isEmpty() && !finisher
}
