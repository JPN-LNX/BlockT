package com.jpnlnx.ct.core

import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * Exercice réalisé pendant une séance, avec la partie où il a été fait. Movement Pattern : tour (1…), place dans
 * le tour (1 à 9) et schéma de la place ; 0, 0 et NONE ailleurs.
 */
data class DoneExercise(
    val exercise: Exercise,
    val section: Section,
    val round: Int = 0,
    val position: Int = 0,
    val pattern: Pattern = Pattern.NONE,
)

/**
 * JSON des séances enregistrées (planJson, doneJson). Chaque exercice porte son « block » (force / circuit)
 * et un marqueur « section » (warmup, force, circuit). La lecture reste celle d'avant : les clés inconnues
 * sont ignorées, une séance enregistrée avant le bloc force se relit sans changement.
 */
object SessionJson {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encodePlan(plan: WorkoutPlan): String {
        val obj = json.encodeToJsonElement(WorkoutPlan.serializer(), plan).jsonObject
        val warmup = obj["warmup"]?.jsonArray?.map { withSection(it, Section.WARMUP) }
        val result = JsonObject(obj.toMutableMap().apply { if (warmup != null) put("warmup", JsonArray(warmup)) })
        return json.encodeToString(JsonObject.serializer(), result)
    }

    /**
     * Plan d'une séance enregistrée (ou d'une sauvegarde). Un nombre de tours du bloc force absurde (sauvegarde
     * abîmée) est ramené à [MAX_FORCE_SETS] : relancer la séance ne doit pas construire des millions de phases.
     */
    fun decodePlan(text: String): WorkoutPlan = json.decodeFromString<WorkoutPlan>(text).let {
        if (it.forceSets in 0..MAX_FORCE_SETS) it else it.copy(forceSets = it.forceSets.coerceIn(0, MAX_FORCE_SETS))
    }

    /** Tours du bloc force acceptés à la relecture (le réglage va de 1 à 6). */
    const val MAX_FORCE_SETS = 20

    fun encodeDone(done: List<DoneExercise>): String =
        json.encodeToString(JsonArray.serializer(), JsonArray(done.map { d ->
            val el = withSection(json.encodeToJsonElement(Exercise.serializer(), d.exercise), d.section)
            if (d.round == 0) el else JsonObject(el.jsonObject.toMutableMap().apply {
                put("round", JsonPrimitive(d.round))
                put("position", JsonPrimitive(d.position))
                // « pattern » est déjà le schéma de l'exercice : celui de la place est sous « slotPattern ».
                put("slotPattern", JsonPrimitive(d.pattern.code))
            })
        }))

    fun decodeDone(text: String): List<Exercise> =
        runCatching { json.decodeFromString<List<Exercise>>(text) }.getOrDefault(emptyList())

    /** Partie de chaque exercice réalisé (circuit si la séance est antérieure au bloc force). */
    fun decodeDoneSections(text: String): List<DoneExercise> = runCatching {
        json.parseToJsonElement(text).jsonArray.map { el ->
            val section = (el.jsonObject["section"] as? JsonPrimitive)?.content
            val e = json.decodeFromJsonElement(Exercise.serializer(), el)
            val s = Section.entries.firstOrNull { it.code == section }
                ?: if (e.category == Category.WARMUP) Section.WARMUP else Section.CIRCUIT
            val o = el.jsonObject
            DoneExercise(
                e, s,
                round = (o["round"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0,
                position = (o["position"] as? JsonPrimitive)?.content?.toIntOrNull() ?: 0,
                pattern = Pattern.fromCode((o["slotPattern"] as? JsonPrimitive)?.content) ?: Pattern.NONE,
            )
        }
    }.getOrDefault(emptyList())

    private fun withSection(el: JsonElement, section: Section): JsonElement =
        JsonObject(el.jsonObject.toMutableMap().apply { put("section", JsonPrimitive(section.code)) })
}
