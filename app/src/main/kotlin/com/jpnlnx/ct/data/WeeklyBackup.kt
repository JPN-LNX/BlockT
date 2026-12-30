package com.jpnlnx.ct.data

/**
 * Sauvegarde automatique hebdomadaire : une copie complète (même contenu qu'un export) au plus tous les 7 jours,
 * dans Téléchargements/Vivax, les [KEEP] plus récentes gardées. Seuls les fichiers « Vivax-auto-hebdo-… »
 * écrits par l'appli sont supprimés : ni les exports faits à la main, ni la sauvegarde d'avant le nettoyage.
 * Les copies écrites sous l'ancien nom (« BlockT-auto-hebdo-… », Téléchargements/BlockT) restent lisibles et
 * comptent parmi les [KEEP] plus récentes, triées par leur date.
 */
object WeeklyBackup {
    const val TAG = "hebdo"
    const val PREFIX = "Vivax-auto-$TAG-"
    /** Préfixe des copies hebdomadaires écrites avant le renommage de l'appli (BlockT). */
    const val LEGACY_PREFIX = "BlockT-auto-$TAG-"
    /** Sous-dossiers de Téléchargements : actuel, puis celui d'avant le renommage. */
    const val FOLDER = "Vivax"
    const val LEGACY_FOLDER = "BlockT"
    const val KEEP = 4
    const val INTERVAL_MS = 7L * 24 * 60 * 60 * 1000

    /** Due si aucune sauvegarde hebdomadaire, si la dernière date de 7 jours ou plus, ou si l'horloge a reculé. */
    fun isDue(last: Long?, now: Long): Boolean = last == null || now - last >= INTERVAL_MS || now < last

    /** Fichier de sauvegarde hebdomadaire, sous le nom actuel ou l'ancien. */
    fun isWeekly(name: String): Boolean = (name.startsWith(PREFIX) || name.startsWith(LEGACY_PREFIX)) && name.endsWith(".json")

    /** Date du nom (« 20261220-073000 »), sans préfixe ni extension. */
    fun stamp(name: String): String = name.removePrefix(PREFIX).removePrefix(LEGACY_PREFIX).removeSuffix(".json")

    /** Fichiers hebdomadaires à supprimer : tous sauf les [keep] plus récents (le nom porte la date, triable). */
    fun toDelete(names: List<String>, keep: Int = KEEP): List<String> =
        names.filter(::isWeekly).sortedByDescending(::stamp).drop(keep)
}
