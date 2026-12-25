package com.jpnlnx.ct.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Une séance de l'historique, telle qu'exportée en CSV. */
data class CsvSession(
    val startedAt: Long,
    val activeSec: Int,
    val completed: Boolean,
    val format: String,
    val plannedMinutes: Int,
    val rpe: Int?,
    /** Semaine du programme (« 3/5 », « 5/5 deload »), vide hors programme. */
    val programWeek: String,
    val exercises: List<String>,
    /** AMRAP : tours par bloc. */
    val rounds: List<Int> = emptyList(),
    /** For Time : temps en secondes par bloc, ou étapes faites en négatif au plafond. */
    val forTimes: List<Int> = emptyList(),
)

/**
 * Export de l'historique en CSV, pour un tableur : une ligne par séance, séparateur point-virgule (ouvert tel quel
 * par les tableurs réglés en français), UTF-8 avec BOM, champs entre guillemets si besoin.
 */
object HistoryCsv {
    val HEADER = listOf("date", "heure", "format", "duree_prevue_min", "duree_reelle_min", "terminee", "rpe", "semaine_programme",
        "nb_exercices", "exercices", "tours_amrap", "for_time")

    fun encode(sessions: List<CsvSession>, zone: ZoneId = ZoneId.systemDefault()): String {
        val date = DateTimeFormatter.ofPattern("yyyy-MM-dd")
        val time = DateTimeFormatter.ofPattern("HH:mm")
        val lines = sessions.sortedBy { it.startedAt }.map { s ->
            val at = Instant.ofEpochMilli(s.startedAt).atZone(zone)
            listOf(
                at.format(date), at.format(time), s.format, "${s.plannedMinutes}", "%.1f".format(java.util.Locale.ROOT, s.activeSec / 60.0),
                if (s.completed) "oui" else "non", s.rpe?.toString().orEmpty(), s.programWeek, "${s.exercises.size}",
                s.exercises.joinToString(" | "), s.rounds.joinToString(" | "), s.forTimes.joinToString(" | ") { forTime(it) },
            ).joinToString(";") { field(it) }
        }
        return "\uFEFF" + (listOf(HEADER.joinToString(";")) + lines).joinToString("\r\n") + "\r\n"
    }

    /** « 6:42 », ou « plafond (9 ex.) ». */
    private fun forTime(v: Int) = if (v >= 0) "%d:%02d".format(v / 60, v % 60) else "plafond (${-v} ex.)"

    private fun field(v: String): String =
        if (v.any { it == ';' || it == '"' || it == '\n' || it == '\r' }) "\"" + v.replace("\"", "\"\"") + "\"" else v
}
