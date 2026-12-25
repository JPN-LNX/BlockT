package com.jpnlnx.ct.data

/**
 * Sauvegarde automatique hebdomadaire : une copie complète (même contenu qu'un export) au plus tous les 7 jours,
 * dans Téléchargements/BlockT, les [KEEP] plus récentes gardées. Seuls les fichiers « BlockT-auto-hebdo-… »
 * écrits par l'appli sont supprimés : ni les exports faits à la main, ni la sauvegarde d'avant le nettoyage.
 */
object WeeklyBackup {
    const val TAG = "hebdo"
    const val PREFIX = "BlockT-auto-$TAG-"
    const val KEEP = 4
    const val INTERVAL_MS = 7L * 24 * 60 * 60 * 1000

    /** Due si aucune sauvegarde hebdomadaire, si la dernière date de 7 jours ou plus, ou si l'horloge a reculé. */
    fun isDue(last: Long?, now: Long): Boolean = last == null || now - last >= INTERVAL_MS || now < last

    /** Fichiers hebdomadaires à supprimer : tous sauf les [keep] plus récents (le nom porte la date, triable). */
    fun toDelete(names: List<String>, keep: Int = KEEP): List<String> =
        names.filter { it.startsWith(PREFIX) && it.endsWith(".json") }.sortedDescending().drop(keep)
}
