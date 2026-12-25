package com.jpnlnx.ct.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Descriptions textuelles des exercices (bouton Info de la séance), intégrées à l'APK dans
 * `assets/exercise_info.json` : `{ "Nom de l'exercice": { "en": "…", "fr": "…", "es": "…", "zh": "…", "hi": "…", "ar": "…" } }`.
 * Elles disent comment faire le mouvement, plus en détail que les consignes dites à l'oral.
 * Le texte écrit par l'utilisateur dans la bibliothèque ([Exercise.info]) passe avant.
 */
class ExerciseInfo(private val byKey: Map<String, Map<String, String>>) {

    val size: Int get() = byKey.size

    /** Description intégrée de l'exercice nommé [name] dans [lang], puis en anglais, puis en français ; null s'il n'y en a pas. */
    fun builtin(name: String, lang: AppLanguage): String? {
        val texts = byKey[Exercise.nameKey(name)] ?: return null
        return texts[code(lang)]?.takeIf { it.isNotBlank() }
            ?: texts["en"]?.takeIf { it.isNotBlank() }
            ?: texts["fr"]?.takeIf { it.isNotBlank() }
    }

    /** Texte du bouton Info : celui de l'utilisateur s'il en a écrit un, sinon la description intégrée (vide s'il n'y en a pas). */
    fun text(e: Exercise, lang: AppLanguage): String = e.info.trim().ifEmpty { builtin(e.name, lang).orEmpty() }

    /** L'exercice nommé [name] a une description intégrée dans chacune des [AppLanguage]. */
    fun complete(name: String): Boolean = byKey[Exercise.nameKey(name)]?.let { t -> AppLanguage.entries.all { !t[code(it)].isNullOrBlank() } } == true

    companion object {
        val EMPTY = ExerciseInfo(emptyMap())

        private val json = Json { isLenient = true; ignoreUnknownKeys = true }

        /** Clé de langue du fichier : « en », « fr », « es », « zh », « hi », « ar ». */
        fun code(lang: AppLanguage): String = lang.tag.substringBefore('-')

        fun parse(text: String): ExerciseInfo {
            val root = json.parseToJsonElement(text).jsonObject
            val map = root.entries.associate { (name, v) ->
                Exercise.nameKey(name) to (v as? JsonObject).orEmpty().mapNotNull { (k, t) ->
                    (t as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let { k to it }
                }.toMap()
            }
            return ExerciseInfo(map)
        }
    }
}
