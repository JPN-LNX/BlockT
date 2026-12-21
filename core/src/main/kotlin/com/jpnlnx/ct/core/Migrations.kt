package com.jpnlnx.ct.core

/**
 * Requêtes SQL des migrations de la base Room, gardées ici pour être testées sans Android
 * (la migration Room les exécute telles quelles).
 */
object Migrations {
    /** v4 → v5 : colonne « block », « circuit » pour tous les exercices existants (historique, favoris, lastDone gardés). */
    val SQL_4_5 = listOf(
        "ALTER TABLE exercises ADD COLUMN block TEXT NOT NULL DEFAULT 'circuit'",
    )

    /**
     * v5 → v6 : bouton « Trop dur » sur chaque exercice (0 pour tous), effort ressenti et tours d'AMRAP
     * sur chaque séance (vides pour les séances existantes).
     */
    val SQL_5_6 = listOf(
        "ALTER TABLE exercises ADD COLUMN tooHard INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE sessions ADD COLUMN rpe INTEGER",
        "ALTER TABLE sessions ADD COLUMN rounds TEXT",
    )

    /**
     * v6 → v7 : schéma de mouvement principal et secondaire, « none » pour tous ; les valeurs sont ensuite
     * attribuées d'après le nom ([patternUpdates]). Historique, favoris et lastDone gardés.
     */
    val SQL_6_7 = listOf(
        "ALTER TABLE exercises ADD COLUMN pattern TEXT NOT NULL DEFAULT 'none'",
        "ALTER TABLE exercises ADD COLUMN pattern2 TEXT NOT NULL DEFAULT 'none'",
    )

    /** Exercice lu dans la table pendant la migration : identifiant, nom et code de catégorie. */
    data class Row(val id: Long, val name: String, val category: String)

    /**
     * Attribution automatique des schémas après [SQL_6_7] : pour chaque exercice qui en a un, (requête, arguments)
     * à exécuter. Échauffements et étirements restent en « none ».
     */
    fun patternUpdates(rows: List<Row>): List<Pair<String, Array<Any>>> = rows.mapNotNull { r ->
        val cat = Category.fromCode(r.category) ?: Category.BODYWEIGHT
        val p = PatternRules.of(r.name, cat)
        if (p.pattern == Pattern.NONE && p.pattern2 == Pattern.NONE) null
        else "UPDATE exercises SET pattern = ?, pattern2 = ? WHERE id = ?" to arrayOf<Any>(p.pattern.code, p.pattern2.code, r.id)
    }

    /** Bilan affiché à la fin de la migration : exercices par schéma et liste des NONE hors échauffements. */
    fun patternReport(rows: List<Row>): String = PatternRules.report(rows.map { r ->
        val cat = Category.fromCode(r.category) ?: Category.BODYWEIGHT
        Exercise(r.id, r.name, cat, Zone.FULL, 1).withAutoPatterns()
    })
}
