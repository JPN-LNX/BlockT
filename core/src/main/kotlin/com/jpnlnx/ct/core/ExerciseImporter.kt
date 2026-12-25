package com.jpnlnx.ct.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Résultat d'un import, affiché en aperçu avant validation. */
data class ImportResult(
    val exercises: List<Exercise>,
    val errors: List<String>,
    val duplicates: List<String>,
) {
    /** Zones et difficultés sans aucun exercice, par catégorie, une fois l'import ajouté à la base. */
    fun gaps(existing: List<Exercise>): List<String> {
        val all = existing + exercises
        return Category.entries.filter { !it.isRoutine }.flatMap { cat ->
            // La barre ne travaille pas le bas du corps : pas de manque à signaler.
            Zone.entries.filter { !(cat == Category.BAR && it == Zone.LOWER) }.flatMap { z ->
                listOf(false, true).mapNotNull { hard ->
                    val n = all.count { it.category == cat && it.zone == z && it.isHard == hard }
                    if (n == 0) "${cat.label} · ${z.label} · ${if (hard) "difficile" else "facile"}" else null
                }
            }
        }
    }
}

/**
 * Lecture des fichiers d'exercices :
 * - txt : `Nom;Catégorie;Zone;Niveau;Consigne` (ligne d'en-tête facultative, plusieurs consignes séparées par « | » ou « ; »),
 *   et un champ facultatif `Info: …` pour la description du bouton Info ;
 * - html : fichier « Exercise Board », données lues entre les repères @@DATA_START et @@DATA_END.
 */
object ExerciseImporter {
    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    /** Champ « Info: … » (ou « Info : … ») d'une ligne txt : description du bouton Info, pas une consigne. */
    private val INFO_PREFIX = Regex("^\\s*info\\s*:", RegexOption.IGNORE_CASE)

    fun parse(content: String, existingNames: Collection<String> = emptyList(), fileName: String? = null): ImportResult {
        val html = content.contains("@@DATA_START") ||
            fileName?.lowercase()?.let { it.endsWith(".html") || it.endsWith(".htm") } == true
        return if (html) parseBoardHtml(content, existingNames) else parseTxt(content, existingNames)
    }

    fun parseTxt(content: String, existingNames: Collection<String> = emptyList()): ImportResult {
        val rows = content.lines().mapIndexedNotNull { i, raw ->
            val line = raw.trim().removePrefix("﻿")
            if (line.isEmpty() || line.startsWith("#")) return@mapIndexedNotNull null
            val f = line.split(';').map { it.trim() }
            if (normalize(f[0]) == "nom") return@mapIndexedNotNull null
            val label = "Ligne ${i + 1}"
            if (f.size < 4) return@mapIndexedNotNull Row(label, error = "4 champs attendus (nom ; catégorie ; zone ; niveau)")
            val cat = Category.parse(f[1]) ?: return@mapIndexedNotNull Row(label, error = "catégorie inconnue « ${f[1]} »")
            val zone = Zone.parse(f[2]) ?: return@mapIndexedNotNull Row(label, error = "zone inconnue « ${f[2]} »")
            val level = f[3].toIntOrNull()?.takeIf { it in 1..4 }
                ?: return@mapIndexedNotNull Row(label, error = "niveau 1 à 4 attendu, lu « ${f[3]} »")
            val (infoFields, cueFields) = f.drop(4).partition { INFO_PREFIX.containsMatchIn(it) }
            val cues = cueFields.flatMap { it.split('|') }.map { it.trim() }.filter { it.isNotEmpty() }.take(3)
            val info = infoFields.joinToString(" ") { it.replace(INFO_PREFIX, "").trim() }.trim()
            val e = build(f[0], cat, zone, level, cues, false) ?: return@mapIndexedNotNull Row(label, error = "nom vide")
            Row(label, exercise = e.copy(info = info))
        }
        return collect(rows, existingNames)
    }

    fun parseBoardHtml(content: String, existingNames: Collection<String> = emptyList()): ImportResult {
        val array = try {
            extractBoardArray(content)
        } catch (e: IllegalArgumentException) {
            return ImportResult(emptyList(), listOf(e.message ?: "fichier illisible"), emptyList())
        }
        val rows = array.mapIndexed { i, el -> rowFromJson(el as? JsonObject, "Exercice ${i + 1}") }
        return collect(rows, existingNames)
    }

    /** Base intégrée à l'APK (tableau JSON au format de l'Exercise Board, identifiants conservés). */
    fun parseBoardJson(text: String): List<Exercise> {
        val array = json.parseToJsonElement(text).jsonArray
        return array.mapIndexed { i, el ->
            val row = rowFromJson(el as? JsonObject, "Exercice ${i + 1}")
            row.exercise ?: error("${row.label} : ${row.error}")
        }
    }

    private fun extractBoardArray(content: String): JsonArray {
        val start = content.indexOf("@@DATA_START")
        val end = content.indexOf("@@DATA_END", startIndex = maxOf(start, 0))
        require(start >= 0 && end > start) { "repères @@DATA_START / @@DATA_END introuvables" }
        val section = content.substring(start, end)
        val open = section.indexOf('[')
        val close = section.lastIndexOf(']')
        require(open >= 0 && close > open) { "liste d'exercices introuvable entre les repères" }
        return try {
            json.parseToJsonElement(section.substring(open, close + 1)).jsonArray
        } catch (e: Exception) {
            throw IllegalArgumentException("données illisibles : ${e.message?.take(120)}")
        }
    }

    private data class Row(val label: String, val exercise: Exercise? = null, val error: String? = null)

    private fun rowFromJson(o: JsonObject?, label: String): Row {
        if (o == null) return Row(label, error = "objet attendu")
        fun str(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull
        fun int(k: String) = (o[k] as? JsonPrimitive)?.intOrNull
        val name = str("name") ?: return Row(label, error = "champ name manquant")
        val l = "$label « $name »"
        val cat = str("cat")?.let { Category.fromCode(it) ?: Category.parse(it) } ?: return Row(l, error = "catégorie inconnue « ${str("cat")} »")
        val zone = int("col")?.let { Zone.fromNumber(it) } ?: return Row(l, error = "zone (col) 1 à 4 attendue")
        val level = int("diff")?.takeIf { it in 1..4 } ?: return Row(l, error = "niveau (diff) 1 à 4 attendu")
        val cues = (o["cues"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
        val unilateral = (o["unilateral"] as? JsonPrimitive)?.booleanOrNull ?: false
        val halfway = (o["halfway"] as? JsonPrimitive)?.booleanOrNull ?: !unilateral
        val id = (o["id"] as? JsonPrimitive)?.longOrNull ?: 0L
        // « block » absent (Exercise Board ou fichier antérieur) : circuit. Un échauffement reste en circuit.
        val block = if (cat.isRoutine) Block.CIRCUIT else Block.fromCode(str("block"))
        val built = build(name, cat, zone, level, cues, unilateral) ?: return Row(l, error = "nom vide")
        // « pattern » / « pattern2 » absents (fichier d'avant les schémas de mouvement) : règles d'attribution sur le nom.
        val pattern = Pattern.fromCode(str("pattern")) ?: built.pattern
        val pattern2 = Pattern.fromCode(str("pattern2")) ?: built.pattern2
        val mob = (o["mob"] as? JsonPrimitive)?.booleanOrNull ?: false
        val info = str("info")?.trim().orEmpty()
        val height = if (built.category == Category.STRAPS) StrapHeight.fromCode(str("height")) ?: built.height else StrapHeight.NONE
        val e = built.copy(id = id, halfway = halfway, block = block, pattern = pattern, pattern2 = pattern2, mob = mob, info = info, height = height)
        return Row(l, exercise = e)
    }

    private fun build(name: String, cat: Category, zone: Zone, level: Int, cues: List<String>, unilateral: Boolean): Exercise? {
        val n = name.trim().replace(Regex("\\s+"), " ")
        if (n.isEmpty()) return null
        return Exercise(0, n, Category.resolve(cat, n), zone, level, cues.take(3), unilateral).withAutoPatterns()
    }

    private fun collect(rows: List<Row>, existingNames: Collection<String>): ImportResult {
        val seen = existingNames.map { normalize(it) }.toMutableSet()
        val ok = mutableListOf<Exercise>()
        val dup = mutableListOf<String>()
        val errors = mutableListOf<String>()
        for (r in rows) {
            val e = r.exercise
            if (e == null) {
                errors += "${r.label} : ${r.error}"
                continue
            }
            if (!seen.add(normalize(e.name))) dup += e.name else ok += e
        }
        return ImportResult(ok, errors, dup)
    }
}
