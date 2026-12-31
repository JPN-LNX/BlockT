package com.jpnlnx.ct.core

/** Articulations qu'un échauffement prépare, et que les exercices de la séance sollicitent. */
enum class Joint { SHOULDER, WRIST, HIP, KNEE_ANKLE, SPINE }

/**
 * Échauffement accordé à la séance : on regarde les articulations que la partie principale et le bloc force
 * sollicitent (d'après le schéma de mouvement, à défaut la zone), et les échauffements qui les préparent passent
 * en premier.
 */
object WarmupFocus {
    private val BY_NAME = mapOf(
        Joint.SHOULDER to Regex("shoulder|scap|arm circle|pull-apart|external rotation|thread the needle|wall push|dislocate|swimmer|upward dog|inchworm|down ?dog|sun salutation|three-legged|cobra|plank swings|arm bar|chest stretch|reach and rotate", RegexOption.IGNORE_CASE),
        Joint.WRIST to Regex("wrist|wall push|plank|inchworm|down ?dog|sun salutation|scapular push", RegexOption.IGNORE_CASE),
        Joint.HIP to Regex("hip|glute|leg swing|lunge|squat|90/90|cossack|frog|gates|greatest|warrior|crescent|clamshell|half split|butt kicks|shuffle|forward fold|scorpion|hamstring|hinge|spider stretch", RegexOption.IGNORE_CASE),
        Joint.KNEE_ANKLE to Regex("ankle|knee|squat|lunge|butt kicks|shuffle|cossack|heel", RegexOption.IGNORE_CASE),
        Joint.SPINE to Regex("cat-cow|bird-?dog|dead bug|open book|cobra|child|twist|thread the needle|neck|scorpion|forward fold|greatest|sun salutation|torso|thoracic|golf|rotate stretch", RegexOption.IGNORE_CASE),
    )

    /** Articulations préparées par un échauffement, d'après son nom. */
    fun prepares(e: Exercise): Set<Joint> = BY_NAME.filterValues { it.containsMatchIn(e.name) }.keys

    /** Articulations sollicitées par un exercice de la séance. */
    fun loads(e: Exercise): Set<Joint> = when (e.pattern) {
        Pattern.PULL_V, Pattern.PULL_H, Pattern.HANG -> setOf(Joint.SHOULDER)
        Pattern.PUSH_H, Pattern.PUSH_V -> setOf(Joint.SHOULDER, Joint.WRIST)
        Pattern.SQUAT, Pattern.LUNGE -> setOf(Joint.HIP, Joint.KNEE_ANKLE)
        Pattern.HINGE -> setOf(Joint.HIP, Joint.SPINE)
        Pattern.CARRY -> setOf(Joint.SPINE, Joint.SHOULDER)
        Pattern.ROTATION -> setOf(Joint.SPINE)
        else -> when (e.zone) {
            Zone.UPPER -> setOf(Joint.SHOULDER)
            Zone.LOWER -> setOf(Joint.HIP, Joint.KNEE_ANKLE)
            Zone.CORE -> setOf(Joint.SPINE)
            Zone.FULL -> setOf(Joint.HIP, Joint.SHOULDER)
        }
    }

    /** Articulations les plus sollicitées : chacune pèse au moins 20 % des sollicitations de la séance. */
    fun main(worked: List<Exercise>): Set<Joint> {
        val counts = worked.flatMap(::loads).groupingBy { it }.eachCount()
        val total = counts.values.sum()
        if (total == 0) return emptySet()
        return counts.filterValues { it * 5 >= total }.keys
    }
}
