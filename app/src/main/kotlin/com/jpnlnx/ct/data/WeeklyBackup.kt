package com.jpnlnx.ct.data

/**
 * Sauvegarde automatique hebdomadaire : une copie complète (même contenu qu'un export) au plus tous les 7 jours,
 * dans Téléchargements/PrepUrself, les [KEEP] plus récentes gardées. Seuls les fichiers « PrepUrself-auto-hebdo-… »
 * écrits par l'appli sont supprimés : ni les exports faits à la main, ni la sauvegarde d'avant le nettoyage.
 * Les copies écrites sous les anciens noms de l'appli (« BlockT-auto-hebdo-… », « Vivax-auto-hebdo-… »,
 * « PrepareYourself-auto-hebdo-… », dans Téléchargements/BlockT, Téléchargements/Vivax et Téléchargements/PrepareYourself) restent lisibles et comptent parmi les [KEEP] plus récentes,
 * triées par leur date.
 */
object WeeklyBackup {
    const val TAG = "hebdo"
    const val PREFIX = "PrepUrself-auto-$TAG-"
    /** Préfixes des copies hebdomadaires écrites sous les anciens noms de l'appli (BlockT, Vivax, puis Prepare Yourself). */
    val LEGACY_PREFIXES = listOf("PrepareYourself-auto-$TAG-", "Vivax-auto-$TAG-", "BlockT-auto-$TAG-")
    val PREFIXES = listOf(PREFIX) + LEGACY_PREFIXES
    /** Sous-dossier de Téléchargements, puis ceux des anciens noms de l'appli. */
    const val FOLDER = "PrepUrself"
    val LEGACY_FOLDERS = listOf("PrepareYourself", "Vivax", "BlockT")
    val FOLDERS = listOf(FOLDER) + LEGACY_FOLDERS
    const val KEEP = 4
    const val INTERVAL_MS = 7L * 24 * 60 * 60 * 1000

    /** Due si aucune sauvegarde hebdomadaire, si la dernière date de 7 jours ou plus, ou si l'horloge a reculé. */
    fun isDue(last: Long?, now: Long): Boolean = last == null || now - last >= INTERVAL_MS || now < last

    /** Fichier de sauvegarde hebdomadaire, sous le nom actuel ou un ancien. */
    fun isWeekly(name: String): Boolean = PREFIXES.any { name.startsWith(it) } && name.endsWith(".json")

    /** Date du nom (« 20261220-073000 »), sans préfixe ni extension. */
    fun stamp(name: String): String =
        (PREFIXES.firstOrNull { name.startsWith(it) }?.let { name.removePrefix(it) } ?: name).removeSuffix(".json")

    /** Fichiers hebdomadaires à supprimer : tous sauf les [keep] plus récents (le nom porte la date, triable). */
    fun toDelete(names: List<String>, keep: Int = KEEP): List<String> =
        names.filter(::isWeekly).sortedByDescending(::stamp).drop(keep)
}
