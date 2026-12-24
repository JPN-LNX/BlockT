package com.jpnlnx.ct.core

import java.text.Normalizer

/**
 * Recherche d'exercices par nom (onglet Exercices).
 * Insensible à la casse, aux accents et aux tirets ; chaque mot tapé doit apparaître dans le nom,
 * dans n'importe quel ordre (« swing kb » ne trouve rien, « swing kettle » trouve « Kettlebell Swing »).
 */
object ExerciseSearch {

    fun normalize(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    private fun words(query: String) = normalize(query).split(' ').filter { it.isNotEmpty() }

    fun matches(name: String, query: String): Boolean {
        val w = words(query)
        if (w.isEmpty()) return true
        val n = normalize(name)
        return w.all { n.contains(it) }
    }

    /**
     * Rang d'un nom qui correspond : 0 si le nom commence par la recherche, 1 si un mot du nom
     * commence par le premier mot tapé, 2 sinon. Sert à trier les résultats.
     */
    fun rank(name: String, query: String): Int {
        val q = normalize(query)
        val n = normalize(name)
        if (n.startsWith(q)) return 0
        val first = words(query).firstOrNull() ?: return 0
        return if (n.split(' ').any { it.startsWith(first) }) 1 else 2
    }

    /** Filtre et trie : meilleurs rangs d'abord, puis par ordre alphabétique. */
    fun <T> search(items: List<T>, query: String, name: (T) -> String): List<T> =
        items.filter { matches(name(it), query) }
            .sortedWith(compareBy({ rank(name(it), query) }, { name(it).lowercase() }))
}
