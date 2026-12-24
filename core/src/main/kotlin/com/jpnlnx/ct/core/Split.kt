package com.jpnlnx.ct.core

import kotlin.math.floor
import kotlin.math.roundToInt

/** Répartition des exercices entre matériels cochés, par pas de 10 %, total 100 %. */
object Split {
    const val STEP = 10

    /** Répartition égale, le reste allant aux premiers (3 matériels : 40 / 30 / 30). */
    fun equal(equipment: Collection<Equipment>): Map<Equipment, Int> {
        val list = Equipment.entries.filter { it in equipment }
        if (list.isEmpty()) return emptyMap()
        val units = 100 / STEP
        val base = units / list.size
        val rest = units % list.size
        return list.mapIndexed { i, eq -> eq to (base + if (i < rest) 1 else 0) * STEP }.toMap()
    }

    /**
     * Fixe la part d'un matériel et répercute la différence sur les autres
     * (on prend d'abord au plus gros, on rend d'abord au plus petit), chacun gardant au moins 10 %.
     */
    fun adjust(split: Map<Equipment, Int>, eq: Equipment, value: Int): Map<Equipment, Int> {
        if (eq !in split || split.size <= 1) return split
        val others = split.keys.filter { it != eq }
        val v = ((value / STEP.toFloat()).roundToInt() * STEP).coerceIn(STEP, 100 - STEP * others.size)
        val res = split.toMutableMap()
        res[eq] = v
        var excess = res.values.sum() - 100
        while (excess > 0) {
            val o = others.filter { res.getValue(it) > STEP }.maxByOrNull { res.getValue(it) } ?: break
            res[o] = res.getValue(o) - STEP
            excess -= STEP
        }
        while (excess < 0) {
            val o = others.minBy { res.getValue(it) }
            res[o] = res.getValue(o) + STEP
            excess += STEP
        }
        return res
    }

    /**
     * Nombre d'exercices par matériel sur [n] : pourcentage × n arrondi à l'entier inférieur,
     * le reste allant aux matériels qui ont perdu le plus à l'arrondi.
     */
    fun allocate(split: Map<Equipment, Int>, n: Int): Map<Equipment, Int> {
        val active = split.filterValues { it > 0 }
        val total = active.values.sum()
        if (total == 0 || n <= 0) return active.mapValues { 0 }
        val exact = active.mapValues { it.value.toDouble() * n / total }
        val counts = exact.mapValues { floor(it.value).toInt() }.toMutableMap()
        var rest = n - counts.values.sum()
        for (e in exact.entries.sortedByDescending { it.value - floor(it.value) }) {
            if (rest == 0) break
            counts[e.key] = counts.getValue(e.key) + 1
            rest--
        }
        return counts
    }
}
