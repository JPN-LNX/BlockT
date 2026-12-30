package com.jpnlnx.ct.core

/**
 * Références bibliographiques (livres) de chaque format et du bloc force, affichées dans l'onglet Sources et
 * dans la fiche ⓘ de chaque format. Les références restent dans la langue d'origine du livre ; le texte qui
 * explique le lien avec l'appli est traduit dans l'interface (clé [SourceTopic.name]).
 * Livres vérifiés le 22 décembre 2026 (éditeur ou catalogue de bibliothèque).
 */
enum class SourceTopic { CIRCUIT, TABATA, EMOM, AMRAP, PYRAMID, HIIT, MOVEMENT_PATTERN, MOBILITY, FOR_TIME, ENDURANCE, FORCE_BLOCK }

/** Ce que le livre dit du format tel que l'appli le pratique. */
enum class Evidence {
    /** Le livre traite ce format. */
    DIRECT,
    /** Le livre traite un format proche ou un principe, l'appli s'en écarte. */
    RELATED,
    /** Aucun livre ne traite ce format : format propre à Prepare Yourself. */
    NONE,
}

data class BookRef(
    val authors: String,
    val title: String,
    val publisher: String,
    val year: Int,
    /** ISBN-13 avec tirets, null pour un livre sans ISBN (ancien ou autoédité). */
    val isbn: String? = null,
    val note: String? = null,
) {
    /** Référence sur une ligne, pour l'affichage et le bouton Copier. */
    fun citation(): String = buildString {
        append(authors).append(", ").append(title).append(", ").append(publisher).append(", ").append(year)
        if (note != null) append(" (").append(note).append(')')
        if (isbn != null) append(", ISBN ").append(isbn)
        append('.')
    }
}

data class SourceSheet(val topic: SourceTopic, val evidence: Evidence, val books: List<BookRef>)

object Sources {
    private val laursen = BookRef(
        "Paul Laursen, Martin Buchheit", "Science and Application of High-Intensity Interval Training",
        "Human Kinetics", 2019, "978-1-4925-5212-3",
    )

    val sheets: List<SourceSheet> = listOf(
        SourceSheet(SourceTopic.CIRCUIT, Evidence.DIRECT, listOf(
            BookRef("R. E. Morgan, G. T. Adamson", "Circuit Training", "G. Bell and Sons, London", 1957, note = "2nd ed. 1961"),
        )),
        SourceSheet(SourceTopic.TABATA, Evidence.RELATED, listOf(
            BookRef("Izumi Tabata", "Tabata Training: The Science and History of HIIT", "Elsevier", 2022, "978-0-323-91302-7"),
        )),
        SourceSheet(SourceTopic.EMOM, Evidence.RELATED, listOf(crossTraining, kettlebellWod)),
        SourceSheet(SourceTopic.AMRAP, Evidence.DIRECT, listOf(crossTraining, kettlebellWod)),
        SourceSheet(SourceTopic.PYRAMID, Evidence.NONE, listOf(laursen)),
        SourceSheet(SourceTopic.HIIT, Evidence.DIRECT, listOf(
            laursen,
            BookRef("Aurélien Broussal-Derval", "L'art du HIIT", "4 Trainer", 2020, "979-10-91285-62-9", "2e éd."),
        )),
        SourceSheet(SourceTopic.MOVEMENT_PATTERN, Evidence.RELATED, listOf(
            BookRef("Dan John", "Intervention: Course Corrections for the Athlete and Trainer", "On Target Publications", 2013, "978-1-931046-17-6"),
            BookRef("Michael Boyle", "New Functional Training for Sports", "Human Kinetics", 2016, "978-1-4925-3061-9", "2nd ed."),
            BookRef("Juan Carlos Santana", "Functional Training", "Human Kinetics", 2016, "978-1-4504-1482-1"),
        )),
        SourceSheet(SourceTopic.MOBILITY, Evidence.DIRECT, listOf(
            BookRef("Kelly Starrett", "Becoming a Supple Leopard", "Victory Belt", 2015, "978-1-62860-083-4", "2nd ed."),
        )),
        SourceSheet(SourceTopic.FOR_TIME, Evidence.DIRECT, listOf(crossTraining, kettlebellWod)),
        // Endurance douce : le chapitre du NSCA sur l'entraînement aérobie (effort long et modéré) ; l'appli
        // l'applique à un circuit d'exercices faciles plutôt qu'à la course ou au vélo.
        SourceSheet(SourceTopic.ENDURANCE, Evidence.RELATED, listOf(nsca)),
        SourceSheet(SourceTopic.FORCE_BLOCK, Evidence.RELATED, listOf(nsca)),
    )

    private val nsca get() = BookRef(
        "G. Gregory Haff, N. Travis Triplett (NSCA)", "Essentials of Strength Training and Conditioning", "Human Kinetics", 2016, "978-1-4925-0162-6", "4th ed.",
    )
    private val crossTraining get() = BookRef(
        "Aurélien Broussal-Derval, Stéphane Ganneau", "Méthode cross training", "4 Trainer", 2017, "979-10-91285-35-3",
    )
    private val kettlebellWod get() = BookRef("P. Selter", "Kettlebell Killer: Kettlebell WOD Bible", "self-published", 2014)

    fun of(topic: SourceTopic): SourceSheet = sheets.first { it.topic == topic }

    fun of(key: FormatKey): SourceSheet = of(
        when (key) {
            FormatKey.CIRCUIT -> SourceTopic.CIRCUIT
            FormatKey.TABATA -> SourceTopic.TABATA
            FormatKey.EMOM -> SourceTopic.EMOM
            FormatKey.AMRAP -> SourceTopic.AMRAP
            FormatKey.PYRAMID -> SourceTopic.PYRAMID
            FormatKey.HIIT -> SourceTopic.HIIT
            FormatKey.MOVEMENT_PATTERN -> SourceTopic.MOVEMENT_PATTERN
            FormatKey.MOBILITY -> SourceTopic.MOBILITY
            FormatKey.FOR_TIME -> SourceTopic.FOR_TIME
            FormatKey.ENDURANCE -> SourceTopic.ENDURANCE
        },
    )

    /** Contrôle d'un ISBN-13 (chiffre de contrôle). */
    fun isValidIsbn13(isbn: String): Boolean {
        val d = isbn.filter { it.isDigit() }
        if (d.length != 13) return false
        val sum = d.dropLast(1).mapIndexed { i, c -> (c - '0') * if (i % 2 == 0) 1 else 3 }.sum()
        return (10 - sum % 10) % 10 == d.last() - '0'
    }
}
