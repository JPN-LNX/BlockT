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

    /** v7 → v8 : tag « mob » (format Mobilité), faux pour tous ; la bibliothèque réappliquée le pose ensuite. */
    val SQL_7_8 = listOf(
        "ALTER TABLE exercises ADD COLUMN mob INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE sessions ADD COLUMN forTimes TEXT",
    )

    /**
     * v8 → v9 : réparation. La base v8 a d'abord été publiée (build 95) avec la seule colonne « mob », puis
     * « forTimes » a été ajoutée à la même version 8 (builds 96 à 99) : une base créée ou migrée par le build 95
     * n'a pas « forTimes » et Room refusait de l'ouvrir (plantage au lancement). On ajoute ce qui manque, d'après
     * les colonnes présentes ([exerciseCols], [sessionCols], lues par PRAGMA table_info) ; rien sinon.
     */
    fun sql8To9(exerciseCols: Set<String>, sessionCols: Set<String>): List<String> = buildList {
        if ("mob" !in exerciseCols) add(SQL_7_8[0])
        if ("forTimes" !in sessionCols) add(SQL_7_8[1])
    }

    /** v9 → v10 : info textuelle de l'exercice (bouton Info de la séance), vide par défaut. */
    val SQL_9_10 = listOf("ALTER TABLE exercises ADD COLUMN info TEXT NOT NULL DEFAULT ''")

    /** v10 → v11 : hauteur des sangles, vide (automatique : proposée d'après le nom) pour tous. */
    val SQL_10_11 = listOf("ALTER TABLE exercises ADD COLUMN height TEXT NOT NULL DEFAULT ''")

    /** v12 : « Pas en ce moment » (exercice écarté jusqu'à une date, 0 sinon). */
    val SQL_11_12 = listOf("ALTER TABLE exercises ADD COLUMN pausedUntil INTEGER NOT NULL DEFAULT 0")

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
