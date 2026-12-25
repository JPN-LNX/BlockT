package com.jpnlnx.ct.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Hauteur des sangles demandée par un exercice aux sangles (25 décembre 2026) : basse (poignées vers mi-mollet,
 * pieds dans les sangles ou travail au sol), mi-hauteur (sangles longues, poussées et gainages debout), haute
 * (sangles raccourcies, tirages, squats et fentes tenus). NONE pour les autres catégories.
 *
 * La valeur stockée vide (« ») veut dire « automatique » : la hauteur est alors proposée d'après le nom
 * ([StrapHeight.guess]). L'utilisateur peut la changer dans la fiche de l'exercice.
 */
@Serializable
enum class StrapHeight(val code: String) {
    @SerialName("low") LOW("low"),
    @SerialName("mid") MID("mid"),
    @SerialName("high") HIGH("high"),
    @SerialName("") NONE("");

    companion object {
        /** Valeur lue en base ou dans un fichier ; inconnue ou absente : null (automatique). */
        fun fromCode(code: String?): StrapHeight? {
            val c = code?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
            return entries.firstOrNull { it != NONE && (it.code == c || it.name.lowercase() == c) }
        }

        /** Les règles sont essayées dans l'ordre, la première qui correspond l'emporte. */
        private val RULES: List<Pair<Regex, StrapHeight>> = listOf(
            // Debout face aux sangles longues, malgré un mot du sol (« Standing Plank », « Standing Push-up »).
            "standing (push-?ups?|plank|superman|oblique)" to MID,
            "low rows?" to MID,
            // Pieds dans les sangles ou travail au sol.
            "hamstrings?|bridges?|hip press|planks?|push-?ups?|pikes?|tucks?|mountain climbers?|body ?saw|crunch(es)?|burpees?|bulgarian|windshield|superman|l-pull|atomic" to LOW,
            // Sangles longues, buste penché vers l'avant ou rotation debout.
            "chest press|chest fly|triceps|fallout|roll-?outs?|pallof|sprinter" to MID,
            // Sangles raccourcies : tirages et ouvertures, squats, fentes et charnières tenus.
            "rows?|rowing|fly|flys|flies|pulls?|squats?|lunges?|deadlifts?|hinge|lean back|curls?|splits?" to HIGH,
            "rotations?|press|extensions?" to MID,
        ).map { (terms, h) -> Regex("\\b(?:$terms)\\b", RegexOption.IGNORE_CASE) to h }

        /** Hauteur proposée d'après le nom ; NONE hors de la catégorie Sangles, mi-hauteur à défaut de règle. */
        fun guess(name: String, category: Category): StrapHeight {
            if (category != Category.STRAPS) return NONE
            return RULES.firstOrNull { it.first.containsMatchIn(name) }?.second ?: MID
        }

        /** Hauteur d'un exercice : la valeur stockée si elle est réglée, sinon celle proposée d'après le nom. */
        fun resolve(stored: String?, name: String, category: Category): StrapHeight =
            if (category != Category.STRAPS) NONE else fromCode(stored) ?: guess(name, category)
    }
}

/** Règles de la hauteur des sangles dans la séance. */
object Straps {
    /** Transition allongée à 30 s quand la hauteur change entre deux exercices aux sangles. */
    const val CHANGE_SEC = 30

    /**
     * Hauteur de chaque phase où il faut régler les sangles : la phase (transition, pause, repos, préparation)
     * qui précède un exercice aux sangles dont la hauteur diffère de celle du dernier exercice aux sangles
     * (ou le premier exercice aux sangles de la séance). AMRAP et For Time : la hauteur du premier exercice aux
     * sangles du bloc.
     */
    internal fun mark(phases: List<Phase>): List<Phase> {
        var current = StrapHeight.NONE
        return phases.map { p ->
            val out = if (p.exercise == null || p.type == PhaseType.GET_READY) {
                val want = p.next?.height ?: StrapHeight.NONE
                if (want != StrapHeight.NONE && want != current) p.copy(straps = want, strapsChange = current != StrapHeight.NONE) else p
            } else p
            // La hauteur en place après la phase : celle du dernier exercice aux sangles fait.
            val done = if (p.group.isNotEmpty()) p.group.lastOrNull { it.height != StrapHeight.NONE }?.height
            else p.exercise?.height?.takeIf { it != StrapHeight.NONE }
            if (out.straps != StrapHeight.NONE) current = out.straps
            if (done != null) current = done
            out
        }
    }

    /**
     * Transition allongée à [CHANGE_SEC] quand la hauteur change, temps compté dans la durée totale : il est repris
     * sur la pause entre blocs qui suit (qui garde au moins [CHANGE_SEC]). Seules les transitions sont allongées :
     * les pauses et repos des formats au rythme imposé (Tabata, EMOM, HIIT) et les transitions de Movement Pattern
     * (effort et transition imposés) gardent leur durée ; la hauteur y est seulement annoncée.
     */
    /** Temps ajouté par les transitions allongées (moins celui repris sur les pauses). */
    fun extraSeconds(plan: WorkoutPlan): Int {
        val marked = mark(Timeline.phasesOf(plan))
        return Timeline.totalSeconds(extend(marked)) - Timeline.totalSeconds(marked)
    }

    internal fun extend(phases: List<Phase>): List<Phase> {
        var debt = 0
        val out = phases.map { p ->
            when {
                p.type == PhaseType.TRANSITION && p.strapsChange && p.pattern == Pattern.NONE && p.durationSec < CHANGE_SEC -> {
                    debt += CHANGE_SEC - p.durationSec
                    p.copy(durationSec = CHANGE_SEC)
                }
                p.type == PhaseType.PAUSE && debt > 0 -> {
                    val take = minOf(debt, spare(p))
                    debt -= take
                    p.copy(durationSec = p.durationSec - take)
                }
                else -> p
            }
        }.toMutableList()
        // Reste (dernier bloc) : repris sur les pauses précédentes, de la plus proche à la plus lointaine.
        for (i in out.indices.reversed()) {
            if (debt <= 0) break
            val p = out[i]
            if (p.type != PhaseType.PAUSE) continue
            val take = minOf(debt, spare(p))
            debt -= take
            out[i] = p.copy(durationSec = p.durationSec - take)
        }
        return out
    }

    /** Temps qu'une pause peut céder : elle garde au moins [CHANGE_SEC] pour régler les sangles. */
    private fun spare(p: Phase) = p.durationSec - minOf(p.durationSec, CHANGE_SEC)
}
