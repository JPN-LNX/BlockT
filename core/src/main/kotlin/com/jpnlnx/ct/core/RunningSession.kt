package com.jpnlnx.ct.core

import kotlinx.serialization.Serializable

/**
 * Séance en cours, mise de côté régulièrement pendant qu'elle tourne : si Android tue l'appli (mémoire, plantage,
 * arrêt forcé), la séance est reprise à la réouverture là où elle en était, en pause.
 */
data class RunningSession(
    val plan: WorkoutPlan,
    val index: Int,
    val remainingMs: Long,
    val startedAt: Long,
    val activeMs: Long,
    val done: List<DoneExercise>,
    val rounds: Map<Int, Int>,
    val step: Int,
    val stepStartMs: Long,
    val forTimes: Map<Int, Int>,
    /** Heure (horloge murale) de la mise de côté. */
    val savedAt: Long,
) {
    companion object {
        /** Au-delà, la séance n'est plus reprise : elle est enregistrée comme interrompue. */
        const val MAX_AGE_MS = 3 * 60 * 60 * 1000L

        @Serializable
        private data class Stored(
            val planJson: String,
            val index: Int,
            val remainingMs: Long,
            val startedAt: Long,
            val activeMs: Long,
            val doneJson: String,
            val rounds: Map<Int, Int> = emptyMap(),
            val step: Int = 0,
            val stepStartMs: Long = 0,
            val forTimes: Map<Int, Int> = emptyMap(),
            val savedAt: Long,
        )

        fun encode(s: RunningSession): String = SessionJson.json.encodeToString(
            Stored.serializer(),
            Stored(SessionJson.encodePlan(s.plan), s.index, s.remainingMs, s.startedAt, s.activeMs, SessionJson.encodeDone(s.done),
                s.rounds, s.step, s.stepStartMs, s.forTimes, s.savedAt),
        )

        /** null si le texte est illisible ou incohérent avec son plan. */
        fun decode(text: String): RunningSession? = runCatching {
            val st = SessionJson.json.decodeFromString(Stored.serializer(), text)
            val plan = SessionJson.decodePlan(st.planJson)
            val phases = Timeline.build(plan)
            if (st.index !in phases.indices) return null
            RunningSession(
                plan, st.index, st.remainingMs.coerceIn(1, phases[st.index].durationSec * 1000L), st.startedAt, st.activeMs,
                SessionJson.decodeDoneSections(st.doneJson), st.rounds, st.step, st.stepStartMs, st.forTimes, st.savedAt,
            )
        }.getOrNull()
    }
}
