package com.jpnlnx.ct.core

import kotlin.math.abs
import kotlin.math.floor
import kotlin.random.Random

/**
 * Historique utile à la rotation : les exercices écartés du tirage ([recentIds]) et la date de dernière
 * réalisation de chaque exercice ([lastDone], en millisecondes).
 *
 * Seuls les exercices de la séance précédente sont écartés, et seulement si elle avait le même format
 * (Circuit, Tabata, Movement Pattern…). Les favoris ne sont jamais écartés.
 */
data class Rotation(
    val recentIds: Set<Long> = emptySet(),
    val lastDone: Map<Long, Long> = emptyMap(),
) {
    /** La dernière séance réalisée : son format et les identifiants de ses exercices. */
    data class Previous(val format: FormatKey, val ids: Collection<Long>)

    companion object {
        val NONE = Rotation()

        /**
         * Rotation d'une séance au format [format] : les exercices de [previous] sont écartés si elle avait le même
         * format, hors [favorites].
         */
        fun from(previous: Previous?, format: FormatKey, lastDone: Map<Long, Long>, favorites: Set<Long> = emptySet()) =
            Rotation(
                if (previous == null || previous.format != format) emptySet() else previous.ids.toSet() - favorites,
                lastDone,
            )

        /** [lastSessions] : les identifiants réalisés à chaque séance, de la plus récente à la plus ancienne (même format). */
        fun from(lastSessions: List<Collection<Long>>, lastDone: Map<Long, Long>) =
            Rotation(lastSessions.firstOrNull().orEmpty().toSet(), lastDone)
    }
}

class SessionGenerator(private val random: Random = Random.Default) {

    companion object {
        const val WARMUP_COUNT = 10
        const val WARMUP_SEC = 30
        const val BLOCK_SIZE = 4
        /** Durée d'un étirement du retour au calme (de chaque côté s'il est unilatéral). */
        const val COOLDOWN_SEC = 30
        const val COOLDOWN_MIN = 4
        const val COOLDOWN_MAX = 6
        /** « Trop dur » : un exercice marqué n'est gardé qu'une fois sur 4 dans le tirage. */
        const val TOO_HARD_ODDS = 4
        /** Circuit sans pause : dépassement accepté de la durée réglée, pour ne pas perdre un bloc presque entier. */
        const val NO_PAUSE_MARGIN_SEC = 120

        fun warmupSeconds(settings: SessionSettings) = if (settings.warmup) settings.warmupCount * WARMUP_SEC else 0

        /** Temps réservé au retour au calme : 4 min (3 min pour une séance de moins de 30 min), transition comprise. */
        fun cooldownSeconds(settings: SessionSettings): Int = when {
            settings.cooldown == CooldownMode.OFF -> 0
            settings.totalMinutes >= 30 -> 4 * 60
            else -> 3 * 60
        }

        /** Durée d'un bloc du circuit, pause comprise. */
        fun circuitBlockSeconds(settings: SessionSettings): Int =
            BLOCK_SIZE * settings.effortSec + (BLOCK_SIZE - 1) * settings.transitionSec + settings.pauseSec

        /** Temps que le bloc force peut prendre : la durée totale moins l'échauffement et au moins un bloc de circuit. */
        fun forceAvailableSeconds(settings: SessionSettings, cooldownSec: Int = cooldownSeconds(settings)): Int =
            settings.totalMinutes * 60 - warmupSeconds(settings) - cooldownSec - Finisher.seconds(settings) - circuitBlockSeconds(settings)

        /** Durée prévue du bloc force avec les réglages seuls (assez d'exercices Force supposés). */
        fun plannedForceSeconds(settings: SessionSettings, cooldownSec: Int = cooldownSeconds(settings)): Int =
            ForceBlock.format(settings, settings.forceExercises, forceAvailableSeconds(settings, cooldownSec))
                ?.let { ForceBlock.seconds(it.count, it.sets, settings) } ?: 0

        /**
         * Nombre de blocs du circuit = (durée totale − échauffement − bloc force) ÷ (4 × effort + 3 × transition + pause),
         * au moins 1.
         */
        fun blockCount(
            settings: SessionSettings,
            forceSeconds: Int = plannedForceSeconds(settings),
            cooldownSec: Int = cooldownSeconds(settings),
        ): Int {
            val available = settings.totalMinutes * 60 - warmupSeconds(settings) - cooldownSec - forceSeconds - Finisher.seconds(settings)
            if (settings.format != WorkoutFormat.CIRCUIT && settings.format != WorkoutFormat.ENDURANCE) {
                return (Formats.exerciseCount(settings, available) + BLOCK_SIZE - 1) / BLOCK_SIZE
            }
            if (settings.pauseSec == 0) {
                // Sans pause, le chrono met une transition entre deux blocs : n blocs durent n × (4 × effort
                // + 3 × transition) + (n − 1) × transition. On les compte, avec 2 min de marge au plus.
                val block = BLOCK_SIZE * (settings.effortSec + settings.transitionSec)
                return ((available + settings.transitionSec + NO_PAUSE_MARGIN_SEC) / block.coerceAtLeast(1)).coerceAtLeast(1)
            }
            // Pas de pause après le dernier bloc : n blocs durent n × bloc − pause.
            return ((available + settings.pauseSec) / circuitBlockSeconds(settings)).coerceAtLeast(1)
        }

        /** Nombre d'exercices de la partie principale (Tabata : un par exercice, sinon des blocs de 4). */
        fun exerciseCount(settings: SessionSettings, cooldownSec: Int = cooldownSeconds(settings)): Int =
            if (settings.format == WorkoutFormat.TABATA) {
                Formats.exerciseCount(settings, settings.totalMinutes * 60 - warmupSeconds(settings) - cooldownSec)
            } else BLOCK_SIZE * blockCount(settings, cooldownSec = cooldownSec)

        /**
         * Niveau de chaque bloc du circuit, en pyramide : montée 1, 2, 3, 4 jusqu'au milieu, puis redescente 4, 3, 2, 1.
         * Moitié montante de h = ⌈n / 2⌉ blocs (le bloc du milieu compris si n est impair), la redescente en miroir.
         * Circuit court (h < 4) : un niveau à la fois (6 blocs : 1, 2, 3, 3, 2, 1). Circuit long : paliers répartis
         * régulièrement de 1 à 4 (10 blocs : 1, 2, 3, 3, 4, 4, 3, 3, 2, 1).
         */
        fun blockLevels(n: Int): List<Int> {
            if (n <= 0) return emptyList()
            val h = (n + 1) / 2
            val up = (0 until h).map { i ->
                if (h < 4) i + 1
                else 1 + floor(3.0 * i / (h - 1) + 0.5).toInt()
            }
            val down = up.take(n - h).reversed()
            return up + down
        }

        /** Mode alternance : bloc pair facile, difficile, facile, difficile ; bloc impair : l'inverse. */
        fun isHardSlot(block: Int, position: Int): Boolean = (block + position) % 2 == 1

        /** Niveaux à essayer pour une place de niveau [level] : le niveau exact, puis le plus proche, en dessous d'abord. */
        fun levelOrder(level: Int): List<Int> = (1..4).sortedWith(compareBy({ abs(it - level) }, { it }))
    }

    /** Place du circuit : niveau du bloc en pyramide, ou place facile / difficile en alternance. */
    data class Slot(
        val block: Int,
        val position: Int,
        val level: Int,
        val alternate: Boolean = false,
        val light: Boolean = false,
        /** Zones cochées, en boucle sur les places successives (les 4 zones : haut, bas, core, full body). */
        val zones: List<Zone> = Zone.entries,
    ) {
        val zone: Zone get() = zones[(block * BLOCK_SIZE + position) % zones.size]
        val hard: Boolean get() = when {
            light -> false
            alternate -> isHardSlot(block, position)
            else -> level >= 3
        }

        /**
         * Niveaux acceptés, par ordre de préférence. Pyramide : le niveau du bloc puis un voisin (± 1).
         * Alternance : une place difficile prend un 3-4 ou, à défaut, un 1-2 ; une place facile un 1-2.
         * Light Training : toutes les places sont faciles (1-2).
         */
        val accepted: List<Int>
            get() = when {
                light -> listOf(1, 2)
                !alternate -> levelOrder(level).filter { abs(it - level) <= 1 }
                hard -> listOf(3, 4, 1, 2)
                else -> listOf(1, 2)
            }

        /** Clé de répartition des niveaux entre matériels. */
        val levelKey: Int get() = if (alternate) (if (hard) 4 else 1) else level

        /** Un favori va sur une place de sa zone et de son niveau (pyramide) ou de sa difficulté (alternance). */
        fun fits(e: Exercise): Boolean = e.zone == zone && if (alternate) e.isHard == hard else e.level == level

        /** Niveau enregistré dans le plan (0 en alternance). */
        val planLevel: Int get() = if (alternate) 0 else level
    }

    fun generate(library: List<Exercise>, settingsIn: SessionSettings, rotation: Rotation = Rotation.NONE): WorkoutPlan {
        // Endurance douce : blocs de circuit sans pause, exercices faciles seulement.
        val settings = settingsIn.withEnduranceLocks()
        if (settings.movementPattern) return generateMovementPattern(library, settings.withMovementPatternLocks(), rotation)
        if (settings.mobility) return Mobility.Generator(random).plan(library, settings, rotation)
        // Transitions allongées pour régler les sangles : comptées dans la durée totale (reprises sur les pauses). Si
        // elles font encore dépasser la durée réglée (de plus de 2 min sans pause, marge déjà admise), la séance est
        // refaite avec un bloc de moins.
        val margin = if (settings.pauseSec == 0) NO_PAUSE_MARGIN_SEC else 0
        var drop = 0
        while (true) {
            val plan = generateBlocks(library, settings, rotation, drop)
            val extra = Straps.extraSeconds(plan)
            val over = plan.estimatedSeconds() - plan.settings.totalMinutes * 60
            if (extra <= 0 || over <= maxOf(margin, over - extra) || plan.blocks.size <= 1) return plan
            drop++
        }
    }

    private fun generateBlocks(library: List<Exercise>, settings: SessionSettings, rotation: Rotation, drop: Int): WorkoutPlan {
        val s = if (settings.selected.isEmpty()) settings.copy(split = mapOf(Equipment.BODYWEIGHT to 100)) else settings
        // Écarte les exercices dont tout le matériel n'est pas coché (ex. « Bar Band Assisted » sans élastique)
        // et ceux exclus par « Trop dur ».
        val available = library.filter { it.availableWith(s.selected) && !it.excluded && s.allows(it) }
        val zones = s.activeZones
        // Temps du retour au calme réservé seulement s'il y a des étirements dans la bibliothèque.
        val cooldownSec = if (available.any { it.category == Category.COOLDOWN }) cooldownSeconds(s) else 0
        // Bloc force : exercices Force de niveau 3-4 du matériel coché (Poids du corps en complément).
        // Zones choisies : seuls les exercices Force de ces zones (Haut seul : tirages et poussées, sans jambes).
        val forcePool = available.filter { e -> e.forForceBlock && e.zone in zones && (s.selected + Equipment.BODYWEIGHT).any { it.accepts(e) } }
        val forceFormat = ForceBlock.format(s, forcePool.distinctBy { it.key }.size, forceAvailableSeconds(s, cooldownSec))
        val forceSkipped = s.forceActive && s.forceMinutes > 0 && forcePool.isEmpty()
        val drawn = forceFormat?.let { ForceBlock.pick(forcePool, s, it.count, rotation, random) } ?: emptyList()
        // Moins d'exercices trouvés que prévu (noms en double) : format recalculé.
        val format = if (forceFormat != null && drawn.size < forceFormat.count) {
            ForceBlock.format(s, drawn.size, forceAvailableSeconds(s, cooldownSec))
        } else forceFormat
        val force = if (format == null) emptyList() else drawn.take(format.count)
        // Un exercice marqué Force sert aussi au circuit, sauf s'il est déjà dans le bloc force de la séance.
        val forceKeys = force.map { it.exercise.key }.toSet()
        val exercises = available.filter { it.key !in forceKeys }
        val plannedForce = if (force.isEmpty()) 0 else ForceBlock.seconds(force.size, format!!.sets, s)
        val blocks = (blockCount(s, plannedForce, cooldownSec) - drop).coerceAtLeast(1)
        // Tabata : un exercice par Tabata, le dernier bloc peut être incomplet.
        val count = if (s.format == WorkoutFormat.TABATA) exerciseCount(s, cooldownSec) else blocks * BLOCK_SIZE
        // Light Training : places faciles uniquement, tirées comme les places faciles de l'alternance.
        val light = s.circuitMode == CircuitMode.LIGHT
        val alternate = s.circuitMode == CircuitMode.ALTERNATE || light
        val levels = if (light) List(blocks) { 1 } else s.programLevels(blockLevels(blocks))
        // Tabata : seules les places jouées comptent pour la répartition (le dernier bloc peut être incomplet).
        val slots = (0 until blocks).flatMap { b -> (0 until BLOCK_SIZE).map { Slot(b, it, levels[b], alternate, light, zones) } }
            .take(count)
        val targets = Split.allocate(s.split, slots.size)

        // Les favoris d'abord, dans la part de leur matériel ; le reste des places est distribué ensuite.
        // Choix aléatoire : aucun favori n'est placé d'avance, tous les exercices passent par le tirage.
        val favorites = if (s.exerciseChoice == ExerciseChoice.RANDOM) emptyMap()
        else placeFavorites(exercises, s.selected, slots, targets, rotation)
        val actual = mutableMapOf<Equipment, Int>()
        favorites.values.forEach { actual[it.equipment] = (actual[it.equipment] ?: 0) + 1 }
        val free = slots.indices.filter { it !in favorites }
        val left = targets.mapValues { (eq, n) -> n - (actual[eq] ?: 0) }
        val seen = favorites.values.groupingBy { it.equipment to it.zone }.eachCount()
        val capacity = Capacity.of(exercises, s.selected).apply { favorites.values.forEach { take(it.equipment, it.exercise) } }
        val assigned = free.zip(assignEquipment(free.map { slots[it] }, left, seen, capacity)).toMap()

        // Pas deux fois le même exercice, noms quasi identiques compris, tant que le matériel coché en a d'autres.
        // Places de chaque exercice dans la séance, pour espacer les répétitions quand il faut en faire.
        val placedAt = mutableMapOf<String, MutableList<Int>>()
        favorites.forEach { (i, p) -> placedAt.getOrPut(p.exercise.key) { mutableListOf() } += i }
        // Sangles : une seule hauteur par bloc quand c'est possible (les favoris aux sangles la fixent d'abord).
        val heights = HeightPlan(slots, assigned, exercises, rotation, acrossBlocks = s.pauseSec < Straps.CHANGE_SEC)
        favorites.forEach { (i, p) -> heights.record(i, p.exercise) }
        val planned = slots.mapIndexed { i, slot ->
            favorites[i] ?: pick(exercises, s.selected, slot, assigned.getValue(i), targets, actual, Placed(i, placedAt), rotation, heights)
                .also { p ->
                    heights.record(i, p.exercise)
                    placedAt.getOrPut(p.exercise.key) { mutableListOf() } += i
                    actual[p.equipment] = (actual[p.equipment] ?: 0) + 1
                }
        }
        val main = planned
        // Finisher : un exercice de plus, absent du reste de la séance.
        val finisher = if (s.finisherActive) pickFinisher(exercises, s, (force + main).map { it.exercise.key }.toSet(), rotation) else null
        val worked = force + main + listOfNotNull(finisher)
        val warm = if (s.warmup) warmup(exercises, rotation, worked.map { it.exercise }, s.warmupCount) else emptyList()
        return WorkoutPlan(
            settings = s,
            warmup = warm,
            blocks = main.chunked(BLOCK_SIZE),
            force = force,
            forceSets = if (force.isEmpty()) 0 else format!!.sets,
            forceSkipped = forceSkipped,
            cooldown = if (cooldownSec > 0) cooldown(available, worked.map { it.exercise.zone }, cooldownSec, rotation) else emptyList(),
            finisher = finisher,
        )
    }

    /**
     * Exercice du finisher (Tabata de 4 min) : full body si la zone est cochée (sinon la dernière zone cochée), du
     * matériel coché, absent de [used], pas unilatéral (20 s ne laissent pas changer de côté), de niveau 2-3 (1-2 en
     * Light Training, à défaut tout niveau permis), hors séance précédente si possible, les moins récents d'abord.
     * À défaut, un exercice Poids du corps en complément ; null si rien ne convient.
     */
    internal fun pickFinisher(exercises: List<Exercise>, s: SessionSettings, used: Set<String>, rotation: Rotation): PlannedExercise? {
        // Full body de préférence ; si la séance a déjà pris tous ceux qui conviennent (séance longue, bibliothèque
        // réduite), une autre zone cochée, de la dernière à la première.
        val zones = (listOf(if (Zone.FULL in s.activeZones) Zone.FULL else s.activeZones.last()) + s.activeZones.reversed()).distinct()
        val light = s.circuitMode == CircuitMode.LIGHT
        val wanted = if (light) 1..2 else 2..3
        fun pool(eqs: List<Equipment>, zone: Zone) = exercises.filter { e ->
            !e.category.isRoutine && !e.unilateral && e.zone == zone && e.key !in used && eqs.any { it.accepts(e) } && (!light || !e.isHard)
        }
        var complement = false
        var candidates = emptyList<Exercise>()
        for (zone in zones) {
            complement = false
            candidates = pool(s.selected.ifEmpty { listOf(Equipment.BODYWEIGHT) }, zone)
            if (candidates.isEmpty() && Equipment.BODYWEIGHT !in s.selected) {
                candidates = pool(listOf(Equipment.BODYWEIGHT), zone)
                complement = true
            }
            if (candidates.isNotEmpty()) break
        }
        if (candidates.isEmpty()) return null
        val leveled = candidates.filter { it.level in wanted }.ifEmpty { candidates }
        val fresh = leveled.filter { it.id !in rotation.recentIds }.ifEmpty { leveled }
        val e = choose(fresh, rotation)
        val eq = (if (complement) listOf(Equipment.BODYWEIGHT) else s.selected.ifEmpty { listOf(Equipment.BODYWEIGHT) }).first { it.accepts(e) }
        return PlannedExercise(e, eq, e.zone, hardSlot = e.isHard, complement = complement, level = e.level)
    }

    /** Changer, sur le finisher : un autre exercice qui convient, absent de la séance. */
    fun swapFinisher(plan: WorkoutPlan, library: List<Exercise>, rotation: Rotation = Rotation.NONE): WorkoutPlan? {
        val current = plan.finisher ?: return null
        val s = plan.settings
        val exercises = library.filter { it.availableWith(s.selected) && !it.excluded && s.allows(it) }
        val used = plan.mainExercises.map { it.exercise.key }.toSet()
        val replaced = pickFinisher(exercises, s, used, rotation) ?: return null
        return if (replaced.exercise.key == current.exercise.key) null else plan.copy(finisher = replaced)
    }

    /** Place d'un exercice de la partie principale : bloc force, place d'un bloc, ou finisher. */
    sealed interface Place {
        data class Force(val index: Int) : Place
        data class InBlock(val block: Int, val position: Int) : Place
        data object Finish : Place
    }

    /** Première place de [target] dans la partie principale (null s'il n'y est pas). */
    fun placeOf(plan: WorkoutPlan, target: Exercise): Place? {
        plan.force.indexOfFirst { it.exercise.id == target.id }.takeIf { it >= 0 }?.let { return Place.Force(it) }
        plan.blocks.forEachIndexed { b, list ->
            list.indexOfFirst { it.exercise.id == target.id }.takeIf { it >= 0 }?.let { return Place.InBlock(b, it) }
        }
        return if (plan.finisher?.exercise?.id == target.id) Place.Finish else null
    }

    fun at(plan: WorkoutPlan, place: Place): PlannedExercise? = when (place) {
        is Place.Force -> plan.force.getOrNull(place.index)
        is Place.InBlock -> plan.blocks.getOrNull(place.block)?.getOrNull(place.position)
        Place.Finish -> plan.finisher
    }

    /** Changer, où que soit la place. */
    fun swapAt(plan: WorkoutPlan, place: Place, library: List<Exercise>, rotation: Rotation = Rotation.NONE): WorkoutPlan? = when (place) {
        is Place.Force -> swapForce(plan, place.index, library, rotation)
        is Place.InBlock -> swap(plan, place.block, place.position, library, rotation)
        Place.Finish -> swapFinisher(plan, library, rotation)
    }

    /**
     * « Pas le matériel sous la main » : un exercice au poids du corps de la même zone (du même schéma en Movement
     * Pattern), du niveau le plus proche (en dessous d'abord), absent de la séance, hors séance précédente si possible.
     * Null si la place est déjà au poids du corps ou si rien ne convient.
     */
    fun bodyweightAt(plan: WorkoutPlan, place: Place, library: List<Exercise>, rotation: Rotation = Rotation.NONE): WorkoutPlan? {
        val current = at(plan, place) ?: return null
        if (current.exercise.category == Category.BODYWEIGHT || current.exercise.category.isRoutine) return null
        val used = plan.mainExercises.map { it.exercise.key }.toSet()
        val s = plan.settings
        val pool = library.filter { e ->
            e.category == Category.BODYWEIGHT && !e.excluded && s.allows(e) && e.key !in used && e.zone == current.zone &&
                (current.pattern == Pattern.NONE || e.hasPattern(current.pattern)) &&
                (place !is Place.Finish || !e.unilateral) &&
                (s.circuitMode != CircuitMode.LIGHT || !e.isHard)
        }.ifEmpty { return null }
        val target = current.targetLevel
        val nearest = levelOrder(target).firstNotNullOf { l -> pool.filter { it.level == l }.takeIf { it.isNotEmpty() } }
        val fresh = nearest.filter { it.id !in rotation.recentIds }.ifEmpty { nearest }
        val e = choose(fresh, rotation)
        val replaced = current.copy(exercise = e, equipment = Equipment.BODYWEIGHT, complement = Equipment.BODYWEIGHT !in s.selected)
        return when (place) {
            is Place.Force -> plan.copy(force = plan.force.mapIndexed { i, x -> if (i == place.index) replaced else x })
            is Place.InBlock -> plan.copy(blocks = plan.blocks.mapIndexed { b, list ->
                if (b != place.block) list else list.mapIndexed { p, x -> if (p == place.position) replaced else x }
            })
            Place.Finish -> plan.copy(finisher = replaced)
        }
    }

    /** « Refaire ce bloc » : chaque exercice du bloc qui n'est pas dans [keep] est changé, comme avec Changer. */
    fun regenerateBlock(plan: WorkoutPlan, block: Int, keep: Set<Int>, library: List<Exercise>, rotation: Rotation = Rotation.NONE): WorkoutPlan {
        var p = plan
        for (pos in plan.blocks.getOrNull(block).orEmpty().indices) {
            if (pos !in keep) swap(p, block, pos, library, rotation)?.let { p = it }
        }
        return p
    }

    /** « Refaire ce bloc » sur le bloc force. */
    fun regenerateForce(plan: WorkoutPlan, keep: Set<Int>, library: List<Exercise>, rotation: Rotation = Rotation.NONE): WorkoutPlan {
        var p = plan
        for (i in plan.force.indices) if (i !in keep) swapForce(p, i, library, rotation)?.let { p = it }
        return p
    }

    /**
     * Régénérer en gardant les exercices verrouillés : chaque exercice de [old] désigné par [locks] reprend sa place
     * dans [fresh] (si la place existe et a la même zone), puis les places de [fresh] qui répètent un exercice
     * verrouillé sont changées.
     */
    fun keepLocked(fresh: WorkoutPlan, old: WorkoutPlan, locks: Locks, library: List<Exercise>, rotation: Rotation = Rotation.NONE): WorkoutPlan {
        if (locks.isEmpty()) return fresh
        val force = fresh.force.toMutableList()
        val keptForce = locks.force.filter { it in force.indices && it in old.force.indices && old.force[it].zone == force[it].zone }.toSet()
        keptForce.forEach { force[it] = old.force[it] }
        val blocks = fresh.blocks.map { it.toMutableList() }
        val keptBlocks = locks.blocks.filter { (b, pos) ->
            val n = blocks.getOrNull(b)?.getOrNull(pos)
            val o = old.blocks.getOrNull(b)?.getOrNull(pos)
            n != null && o != null && n.zone == o.zone && n.pattern == o.pattern
        }.toSet()
        keptBlocks.forEach { (b, pos) -> blocks[b][pos] = old.blocks[b][pos] }
        val keptFinisher = locks.finisher && fresh.finisher != null && old.finisher != null
        var p = fresh.copy(force = force, blocks = blocks, finisher = if (keptFinisher) old.finisher else fresh.finisher)
        val lockedKeys = (keptForce.map { force[it] } + keptBlocks.map { (b, pos) -> blocks[b][pos] } +
            listOfNotNull(if (keptFinisher) old.finisher else null)).map { it.exercise.key }.toSet()
        // Doublons d'un exercice verrouillé : changés.
        p.force.forEachIndexed { i, pe -> if (i !in keptForce && pe.exercise.key in lockedKeys) swapForce(p, i, library, rotation)?.let { p = it } }
        p.blocks.forEachIndexed { b, list ->
            list.forEachIndexed { pos, pe -> if ((b to pos) !in keptBlocks && pe.exercise.key in lockedKeys) swap(p, b, pos, library, rotation)?.let { p = it } }
        }
        if (!keptFinisher && p.finisher?.exercise?.key in lockedKeys) swapFinisher(p, library, rotation)?.let { p = it }
        return p
    }

    /**
     * Format Movement Pattern : échauffement (s'il est coché), tours de 9 exercices (SQUAT, PULL_V, PUSH_H, HINGE,
     * PULL_H, ROTATION, LUNGE, PUSH_V, CARRY), puis retour au calme. Pas de bloc force.
     */
    private fun generateMovementPattern(library: List<Exercise>, s: SessionSettings, rotation: Rotation): WorkoutPlan {
        val available = library.filter { it.availableWith(s.selected) && !it.excluded && s.allows(it) }
        val cooldownSec = if (available.any { it.category == Category.COOLDOWN }) cooldownSeconds(s) else 0
        val rounds = MovementPatternGenerator(random).rounds(available, s, rotation, cooldownSec)
        val worked = rounds.flatten().map { it.exercise.zone }
        return WorkoutPlan(
            settings = s,
            warmup = if (s.warmup) warmup(available, rotation, rounds.flatten().map { it.exercise }, s.warmupCount) else emptyList(),
            blocks = rounds,
            cooldown = if (cooldownSec > 0) cooldown(available, worked, cooldownSec, rotation) else emptyList(),
        )
    }

    /**
     * Exercices distincts de chaque matériel, par zone et par niveau : une place se remplit avec un exercice
     * de son niveau ou, à défaut, d'un niveau voisin (± 1) du même matériel.
     */
    internal class Capacity(private val counts: MutableMap<Pair<Equipment, Zone>, IntArray>) {
        fun canServe(eq: Equipment, slot: Slot): Boolean {
            val c = counts[eq to slot.zone] ?: return false
            return slot.accepted.any { c[it] > 0 }
        }

        fun take(eq: Equipment, slot: Slot) {
            val c = counts[eq to slot.zone] ?: return
            (slot.accepted + levelOrder(slot.level)).firstOrNull { c[it] > 0 }?.let { c[it]-- }
        }

        fun total(eq: Equipment): Int = counts.filterKeys { it.first == eq }.values.sumOf { it.sum() }

        fun copy(): Capacity = Capacity(counts.mapValues { it.value.copyOf() }.toMutableMap())

        /** Comme le tirage : le niveau de la place d'abord, puis les niveaux acceptés dans l'ordre ; false si aucun. */
        fun takeInOrder(eq: Equipment, slot: Slot): Boolean {
            val c = counts[eq to slot.zone] ?: return false
            val l = slot.accepted.firstOrNull { c[it] > 0 } ?: return false
            c[l]--
            return true
        }

        fun take(eq: Equipment, e: Exercise) {
            val c = counts[eq to e.zone] ?: return
            val l = e.level.coerceIn(1, 4)
            if (c[l] > 0) c[l]--
        }

        companion object {
            /** Sans base (tests), toute place peut être tenue par tout matériel. */
            val UNLIMITED: Capacity? = null

            fun of(exercises: List<Exercise>, selected: List<Equipment>): Capacity {
                val counts = mutableMapOf<Pair<Equipment, Zone>, IntArray>()
                for (eq in selected) {
                    exercises.filter { eq.accepts(it) }.distinctBy { it.key }.forEach { e ->
                        counts.getOrPut(eq to e.zone) { IntArray(5) }[e.level.coerceIn(1, 4)]++
                    }
                }
                return Capacity(counts)
            }
        }
    }

    /**
     * Distribue les matériels sur les emplacements, en veillant à ce que chacun passe par toutes les zones
     * et ne reçoive que des places qu'il peut tenir ([capacity]). Les matériels les plus contraints
     * (peu d'exercices pour leur part, comme la barre) choisissent leurs places en premier ; chacun prend
     * la place de la zone, puis de la difficulté, où il est le moins passé, le hasard départageant le reste.
     * Les places qu'aucun matériel restant ne peut tenir vont au matériel qui a encore le plus de places.
     */
    internal fun assignEquipment(
        slots: List<Slot>,
        targets: Map<Equipment, Int>,
        alreadySeen: Map<Pair<Equipment, Zone>, Int> = emptyMap(),
        capacity: Capacity? = Capacity.UNLIMITED,
    ): List<Equipment> {
        val initial = capacity?.copy()
        val result = arrayOfNulls<Equipment>(slots.size)
        val remaining = targets.filterValues { it > 0 }.toMutableMap()
        val seenZone = alreadySeen.toMutableMap()
        val seenLevel = mutableMapOf<Pair<Equipment, Int>, Int>()
        fun canServe(eq: Equipment, slot: Slot) = capacity?.canServe(eq, slot) ?: true
        fun give(i: Int, eq: Equipment) {
            val slot = slots[i]
            result[i] = eq
            capacity?.take(eq, slot)
            remaining[eq] = remaining.getValue(eq) - 1
            if (remaining.getValue(eq) == 0) remaining.remove(eq)
            seenZone[eq to slot.zone] = (seenZone[eq to slot.zone] ?: 0) + 1
            seenLevel[eq to slot.levelKey] = (seenLevel[eq to slot.levelKey] ?: 0) + 1
        }

        // À chaque place, le matériel le plus à l'étroit passe d'abord : places libres qu'il peut tenir
        // (bornées par ses exercices distincts restants) rapportées aux places qu'il lui reste à prendre.
        // Recalculé à chaque tour, pour qu'un matériel limité à quelques zones (la barre) ne se fasse
        // pas prendre ses places par les autres.
        val tieBreak = remaining.keys.shuffled(random).withIndex().associate { it.value to it.index }
        while (true) {
            val free = slots.indices.filter { result[it] == null }
            val margins = remaining.keys.associateWith { eq ->
                val servable = free.count { canServe(eq, slots[it]) }
                minOf(servable, capacity?.total(eq) ?: servable).toDouble() / remaining.getValue(eq)
            }.filterValues { it > 0.0 }
            val eq = margins.keys.minWithOrNull(compareBy<Equipment> { margins.getValue(it) }.thenBy { tieBreak.getValue(it) }) ?: break
            val i = free
                .filter { canServe(eq, slots[it]) }
                .shuffled(random)
                .minWith(
                    compareBy<Int> { seenZone[eq to slots[it].zone] ?: 0 }
                        .thenBy { seenLevel[eq to slots[it].levelKey] ?: 0 }
                )
            give(i, eq)
        }
        // Reste : places qu'aucun matériel n'a pu prendre (le choix de l'exercice se repliera ensuite).
        for (i in slots.indices) {
            if (result[i] != null) continue
            val eq = remaining.keys.shuffled(random).maxByOrNull { remaining.getValue(it) }
                ?: targets.keys.first()
            if (eq in remaining) give(i, eq) else result[i] = eq
        }
        if (initial != null) repairInSlotOrder(slots, result, initial)
        return result.map { it!! }
    }

    /**
     * Les places sont tirées dans l'ordre de la séance, et chacune prend d'abord son propre niveau : un matériel peut
     * alors manquer d'exercices pour une place que la répartition lui croyait possible (une place de niveau 3 prend
     * le seul niveau 3 que la répartition gardait pour une place de niveau 4). On échange alors cette place avec celle
     * d'un autre matériel, si l'échange laisse moins de places impossibles ; les parts ne changent pas.
     */
    private fun repairInSlotOrder(slots: List<Slot>, result: Array<Equipment?>, initial: Capacity) {
        fun failures(): List<Int> {
            val sim = initial.copy()
            return slots.indices.filter { i -> result[i]?.let { !sim.takeInOrder(it, slots[i]) } ?: false }
        }
        var bad = failures()
        repeat(slots.size) {
            val i = bad.firstOrNull() ?: return
            val swap = slots.indices.shuffled(random).firstOrNull { j ->
                if (result[j] == null || result[j] == result[i]) return@firstOrNull false
                val a = result[i]; result[i] = result[j]; result[j] = a
                val better = failures().size < bad.size
                if (!better) { result[j] = result[i]; result[i] = a }
                better
            } ?: return
            bad = failures()
        }
    }

    /**
     * Place les favoris dont le matériel est coché, chacun sur une place de sa zone et de sa difficulté,
     * dans la limite de la part de son matériel. Ils échappent à la rotation ; s'ils sont trop nombreux,
     * les moins récents passent d'abord. Renvoie les places occupées (index de place → exercice).
     */
    internal fun placeFavorites(
        exercises: List<Exercise>,
        selected: List<Equipment>,
        slots: List<Slot>,
        targets: Map<Equipment, Int>,
        rotation: Rotation,
    ): Map<Int, PlannedExercise> {
        val left = targets.toMutableMap()
        val placed = mutableMapOf<Int, PlannedExercise>()
        val keys = mutableSetOf<String>()
        val favorites = exercises
            .filter { it.favorite && !it.category.isRoutine }
            .mapNotNull { e -> selected.firstOrNull { it.accepts(e) }?.let { e to it } }
            .shuffled(random)
            .sortedBy { rotation.lastDone[it.first.id] ?: Long.MIN_VALUE }
        for ((e, eq) in favorites) {
            if ((left[eq] ?: 0) <= 0 || e.key in keys) continue
            val free = slots.indices.filter { it !in placed && slots[it].fits(e) }
            if (free.isEmpty()) continue
            val i = free.random(random)
            placed[i] = PlannedExercise(e, eq, e.zone, slots[i].hard, level = slots[i].planLevel)
            left[eq] = left.getValue(eq) - 1
            keys += e.key
        }
        return placed
    }

    /** Exercices déjà placés dans la séance ([at] : clé du nom → places) et place [index] en cours de tirage. */
    private class Placed(val index: Int, val at: Map<String, List<Int>>) {
        val keys: Set<String> get() = at.keys
        operator fun contains(key: String) = key in at
        fun count(key: String) = at[key]?.size ?: 0
        /** Écart avec la place la plus proche du même exercice. */
        fun distance(key: String) = at[key]?.minOf { abs(it - index) } ?: Int.MAX_VALUE
    }

    /**
     * Hauteur des sangles dans chaque bloc du circuit, pour régler les sangles le moins souvent possible : un exercice
     * aux sangles reprend la hauteur de l'exercice aux sangles qui le précède dans le bloc, quand son matériel, sa
     * zone, son niveau et la rotation laissent le choix (ces règles passent avant ; la hauteur passe avant les moins
     * récents). Sinon, il prend la hauteur qui
     * laisse le plus de choix aux places Sangles suivantes du bloc.
     */
    internal class HeightPlan(
        private val slots: List<Slot>,
        private val assigned: Map<Int, Equipment>,
        private val exercises: List<Exercise>,
        private val rotation: Rotation,
        /** Pause entre blocs trop courte pour régler les sangles : la hauteur se garde aussi d'un bloc au suivant. */
        private val acrossBlocks: Boolean = false,
    ) {
        private val placed = mutableMapOf<Int, StrapHeight>()

        fun record(index: Int, e: Exercise) {
            if (e.height != StrapHeight.NONE) placed[index] = e.height
        }

        /** Parmi [candidates] (déjà filtrés par les autres règles), ceux de la hauteur à garder, s'il y en a. */
        fun prefer(candidates: List<Exercise>, index: Int, used: Set<String>): List<Exercise> {
            val heights = candidates.map { it.height }.filter { it != StrapHeight.NONE }.distinct()
            if (heights.size < 2) return candidates
            val block = slots[index].block
            val inBlock = placed.filterKeys { slots[it].block == block }
            // Hauteur en place : l'exercice aux sangles précédent du bloc, ou à défaut un favori placé plus loin.
            val current = inBlock.filterKeys { it < index }.maxByOrNull { it.key }?.value
                ?: inBlock.filterKeys { it > index }.minByOrNull { it.key }?.value
                ?: if (acrossBlocks) placed.filterKeys { it < index }.maxByOrNull { it.key }?.value else null
            if (current != null && current in heights) return candidates.filter { it.height == current || it.height == StrapHeight.NONE }
            val later = slots.indices.filter { it > index && slots[it].block == block && assigned[it] == Equipment.STRAPS && it !in placed }
            if (later.isEmpty()) return candidates
            val score = heights.associateWith { h ->
                later.count { j ->
                    val slot = slots[j]
                    exercises.any { e ->
                        Equipment.STRAPS.accepts(e) && e.height == h && e.zone == slot.zone && e.key !in used &&
                            (if (slot.alternate) e.isHard == slot.hard else e.level in slot.accepted) && e.id !in rotation.recentIds
                    }
                }
            }
            val best = score.values.max()
            return candidates.filter { it.height == StrapHeight.NONE || score[it.height] == best }
        }
    }

    /**
     * Répétition, quand le matériel n'a plus d'exercice inédit pour la place : le moins répété d'abord,
     * puis le plus éloigné de sa dernière place dans la séance, puis le moins récent.
     */
    private fun chooseRepeat(
        candidates: List<Exercise>,
        used: Placed,
        rotation: Rotation,
        prefer: ((List<Exercise>) -> List<Exercise>)? = null,
    ): Exercise {
        val fewest = candidates.minOf { used.count(it.key) }
        val least = candidates.filter { used.count(it.key) == fewest }
        val farthest = least.maxOf { used.distance(it.key) }
        return choose(least.filter { used.distance(it.key) == farthest }, rotation, prefer)
    }

    private fun pick(
        exercises: List<Exercise>,
        selected: List<Equipment>,
        slot: Slot,
        own: Equipment,
        targets: Map<Equipment, Int>,
        actual: Map<Equipment, Int>,
        used: Placed,
        rotation: Rotation,
        heights: HeightPlan? = null,
    ): PlannedExercise {
        val zone = slot.zone
        // Sangles : à règles égales (moins récents, répétitions espacées), la hauteur déjà prise dans le bloc.
        val prefer: ((List<Exercise>) -> List<Exercise>)? = heights?.let { h -> { c -> h.prefer(c, used.index, used.keys) } }
        fun choose(c: List<Exercise>, rotation: Rotation) = this@SessionGenerator.choose(c, rotation, prefer)
        fun chooseRepeat(c: List<Exercise>, used: Placed, rotation: Rotation) = this@SessionGenerator.chooseRepeat(c, used, rotation, prefer)
        val level = slot.level
        val hard = slot.hard
        // Le matériel prévu, puis les autres matériels cochés du plus en retard au plus en avance sur leur part.
        val order = listOf(own) + selected.filter { it != own }
            .sortedByDescending { (targets[it] ?: 0) - (actual[it] ?: 0) }
        val near = levelOrder(level).filter { abs(it - level) <= 1 }
        val all = levelOrder(level)

        fun candidates(eq: Equipment, wantLevel: Int?, allowRecent: Boolean) = exercises.filter {
            eq.accepts(it) && it.zone == zone && it.key !in used &&
                (wantLevel == null || it.level == wantLevel) &&
                (allowRecent || it.id !in rotation.recentIds)
        }
        fun planned(e: Exercise, eq: Equipment, complement: Boolean = false) =
            PlannedExercise(e, eq, zone, hard, complement, level = slot.planLevel)

        if (slot.alternate) {
            // Alternance : la difficulté passe avant la rotation ; une place difficile prend un facile du même
            // matériel avant de passer à un autre matériel ; une place facile ne prend qu'un facile.
            fun byHardness(eq: Equipment, wantHard: Boolean?, allowRecent: Boolean) = exercises.filter {
                eq.accepts(it) && it.zone == zone && it.key !in used &&
                    (wantHard == null || it.isHard == wantHard) &&
                    (allowRecent || it.id !in rotation.recentIds)
            }
            val wanted = if (hard) listOf(true, false) else listOf(false)
            for (eq in order) {
                for (h in wanted) {
                    for (allowRecent in listOf(false, true)) {
                        val c = byHardness(eq, h, allowRecent)
                        if (c.isNotEmpty()) return planned(choose(c, rotation), eq)
                    }
                }
            }
            // Plus d'exercice inédit de la bonne difficulté dans le matériel coché : on en répète un, espacé
            // au maximum, plutôt que de passer au Poids du corps non coché.
            for (eq in order) {
                for (h in wanted) {
                    val c = exercises.filter { eq.accepts(it) && it.zone == zone && it.isHard == h }
                    if (c.isNotEmpty()) return planned(chooseRepeat(c, used, rotation), eq)
                }
            }
            val complement = Equipment.BODYWEIGHT !in selected
            for (allowRecent in listOf(false, true)) {
                // Light Training : jamais d'exercice difficile, même en complément.
                for (h in if (slot.light) listOf(false) else listOf(hard, null)) {
                    val c = byHardness(Equipment.BODYWEIGHT, h, allowRecent)
                    if (c.isNotEmpty()) return planned(choose(c, rotation), Equipment.BODYWEIGHT, complement)
                }
            }
            // Poids du corps de la zone déjà pris : on en répète un (bonne difficulté d'abord) plutôt que de changer de zone.
            for (h in if (slot.light) listOf(false) else listOf(hard, !hard)) {
                val bodyweight = exercises.filter { Equipment.BODYWEIGHT.accepts(it) && it.zone == zone && it.isHard == h }
                if (bodyweight.isNotEmpty()) return planned(chooseRepeat(bodyweight, used, rotation), Equipment.BODYWEIGHT, complement)
            }
            if (slot.light) {
                // Plus aucun facile de la zone : un facile d'une autre zone, plutôt qu'un difficile,
                // du matériel coché ou du Poids du corps, jamais d'un matériel non coché.
                val allowed = selected + Equipment.BODYWEIGHT
                val easyAll = exercises.filter { e ->
                    !e.category.isRoutine && !e.isHard && e.zone in slot.zones && allowed.any { it.accepts(e) }
                }
                val easy = easyAll.filter { it.key !in used }
                if (easyAll.isNotEmpty()) {
                    val e = if (easy.isNotEmpty()) choose(easy.filter { it.id !in rotation.recentIds }.ifEmpty { easy }, rotation)
                    else chooseRepeat(easyAll, used, rotation)
                    val eq = allowed.first { it.accepts(e) }
                    return planned(e, eq, complement = eq !in selected)
                }
            }
        }

        // Le matériel prévu garde sa place : ses exercices récents reviennent avant de passer à un autre
        // matériel, pour que la répartition suive les pourcentages. Le niveau du bloc passe avant la rotation :
        // un exercice récent du bon niveau revient avant un niveau voisin (± 1, en dessous d'abord).
        // Plus d'exercice inédit à ± 1 dans le matériel coché : on en répète un, espacé au maximum, plutôt que de
        // prendre un niveau plus éloigné (règle du 22 décembre 2026) ; un niveau éloigné ne vient qu'en dernier.
        for (levels in listOf(near, all)) {
            for (eq in order) {
                for (l in levels) {
                    for (allowRecent in listOf(false, true)) {
                        val c = candidates(eq, l, allowRecent)
                        if (c.isNotEmpty()) return planned(choose(c, rotation), eq)
                    }
                }
            }
            for (eq in order) {
                val c = exercises.filter { eq.accepts(it) && it.zone == zone && it.level in levels }
                if (c.isNotEmpty()) {
                    val best = levels.first { l -> c.any { it.level == l } }
                    return planned(chooseRepeat(c.filter { it.level == best }, used, rotation), eq)
                }
            }
        }
        // Complément Poids du corps : le matériel coché n'a aucun exercice pour la zone. Même zone, niveau le plus
        // proche, même si Poids du corps n'est pas coché.
        val complement = Equipment.BODYWEIGHT !in selected
        for (allowRecent in listOf(false, true)) {
            for (l in all) {
                val c = candidates(Equipment.BODYWEIGHT, l, allowRecent)
                if (c.isNotEmpty()) return planned(choose(c, rotation), Equipment.BODYWEIGHT, complement)
            }
        }
        // Poids du corps de la zone déjà pris : on en répète un (niveau le plus proche) plutôt que de changer de zone.
        for (l in all) {
            val c = exercises.filter { Equipment.BODYWEIGHT.accepts(it) && it.zone == zone && it.level == l }
            if (c.isNotEmpty()) return planned(chooseRepeat(c, used, rotation), Equipment.BODYWEIGHT, complement)
        }
        // Base vide ou presque : un exercice hors échauffement du matériel coché ou du Poids du corps ;
        // un autre matériel seulement si la base n'a rien d'autre.
        val allowed = selected + Equipment.BODYWEIGHT
        val own = exercises.filter { e -> !e.category.isRoutine && allowed.any { it.accepts(e) } }
        val any = own.filter { it.key !in used && it.zone in slot.zones }
            .ifEmpty { own.filter { it.key !in used } }
            .ifEmpty { own }
            .ifEmpty { exercises.filter { !it.category.isRoutine && it.key !in used && it.zone in slot.zones } }
            .ifEmpty { exercises.filter { !it.category.isRoutine && it.key !in used } }
            .ifEmpty { exercises.filter { !it.category.isRoutine } }
        require(any.isNotEmpty()) { "Aucun exercice disponible" }
        val e = chooseRepeat(any, used, rotation)
        val eq = allowed.firstOrNull { it.accepts(e) } ?: Equipment.entries.first { it.accepts(e) }
        return planned(e, eq, complement = eq !in selected)
    }

    /**
     * Favorise les exercices faits il y a le plus longtemps (jamais faits en premier), le hasard départageant.
     * Un exercice marqué « Trop dur » ou « Trop facile » (premier appui) n'est gardé qu'une fois sur 4 quand il y a d'autres choix.
     */
    private fun choose(candidates: List<Exercise>, rotation: Rotation, prefer: ((List<Exercise>) -> List<Exercise>)? = null): Exercise {
        val all = candidates.filter { !it.lessOften || random.nextInt(TOO_HARD_ODDS) == 0 }.ifEmpty { candidates }
        // [prefer] (hauteur des sangles) passe avant les moins récents (choix de JPN du 25 décembre 2026) ; la séance
        // précédente reste écartée en amont, par la rotation.
        val pool = prefer?.invoke(all)?.ifEmpty { all } ?: all
        val oldest = pool.minOf { rotation.lastDone[it.id] ?: Long.MIN_VALUE }
        return pool.filter { (rotation.lastDone[it.id] ?: Long.MIN_VALUE) == oldest }.random(random)
    }

    /**
     * Retour au calme : 4 à 6 étirements (30 s, ou 30 s par côté s'ils sont unilatéraux) tenant dans [budgetSec],
     * transition comprise, répartis selon les zones travaillées ([worked]), les moins récents d'abord.
     * Ordre : full body, haut, bas, puis core (au sol, pour finir).
     */
    fun cooldown(library: List<Exercise>, worked: List<Zone>, budgetSec: Int, rotation: Rotation = Rotation.NONE): List<Exercise> {
        val stretches = library.filter { it.category == Category.COOLDOWN && !it.excluded }
            .shuffled(random)
            .sortedWith(compareBy({ it.id in rotation.recentIds }, { rotation.lastDone[it.id] ?: Long.MIN_VALUE }))
        if (stretches.isEmpty()) return emptyList()
        val budget = budgetSec - Timeline.GET_READY_SEC
        // Parts par zone : proportionnelles aux exercices de chaque zone, full body réparti sur toutes les zones.
        val weight = Zone.entries.associateWith { z -> worked.count { it == z } * 2.0 + worked.count { it == Zone.FULL } * 0.5 + 0.1 }
        val picked = mutableListOf<Exercise>()
        var used = 0
        val taken = mutableMapOf<Zone, Int>()
        while (picked.size < COOLDOWN_MAX) {
            val fits = stretches.filter { it !in picked && used + Timeline.cooldownSeconds(it) <= budget }
            if (fits.isEmpty()) break
            // La zone la plus en retard sur sa part, parmi celles qui ont encore un étirement qui tient.
            val zones = fits.map { it.zone }.toSet()
            val zone = zones.maxBy { z -> weight.getValue(z) / (1 + (taken[z] ?: 0)) }
            // Assez de place pour atteindre le minimum : un étirement de 30 s plutôt qu'un unilatéral si besoin.
            val needShort = picked.size < COOLDOWN_MIN &&
                budget - used - Timeline.cooldownSeconds(fits.first { it.zone == zone }) < (COOLDOWN_MIN - picked.size - 1) * COOLDOWN_SEC
            val e = fits.firstOrNull { it.zone == zone && (!needShort || !it.unilateral) }
                ?: fits.firstOrNull { !it.unilateral } ?: fits.first { it.zone == zone }
            picked += e
            used += Timeline.cooldownSeconds(e)
            taken[e.zone] = (taken[e.zone] ?: 0) + 1
        }
        val order = listOf(Zone.FULL, Zone.UPPER, Zone.LOWER, Zone.CORE)
        return picked.sortedBy { order.indexOf(it.zone) }
    }

    /**
     * Échauffement : [count] exercices (10 par défaut, 6 à 16 selon la durée réglée) de la catégorie Échauffement couvrant les 4 zones,
     * les mobilisations douces (niveau 1) d'abord, les plus dynamiques ensuite. Accordé à la séance : parmi les
     * échauffements hors séance précédente, ceux qui préparent les articulations les plus sollicitées par [worked]
     * passent avant les autres (voir [WarmupFocus]), les moins récents d'abord dans chaque groupe.
     */
    fun warmup(exercises: List<Exercise>, rotation: Rotation = Rotation.NONE, worked: List<Exercise> = emptyList(), count: Int = WARMUP_COUNT): List<Exercise> {
        val focus = WarmupFocus.main(worked)
        val ordered = exercises.filter { it.category == Category.WARMUP && !it.excluded }
            .shuffled(random)
            .sortedWith(compareBy(
                { it.id in rotation.recentIds },
                { focus.isNotEmpty() && WarmupFocus.prepares(it).none(focus::contains) },
                { rotation.lastDone[it.id] ?: Long.MIN_VALUE },
            ))
        val picked = mutableListOf<Exercise>()
        for (z in Zone.entries) ordered.firstOrNull { it.zone == z }?.let(picked::add)
        picked += ordered.filter { it !in picked }.take(count - picked.size)
        return picked.shuffled(random).sortedBy { it.level }
    }

    /**
     * Bouton « Changer » du bloc force : un autre exercice Force du même mouvement (tirage, poussée, jambes)
     * si possible, du matériel coché, absent de la séance, sans second exercice unilatéral dans le tri-set.
     * Null s'il n'y en a pas d'autre.
     */
    fun swapForce(plan: WorkoutPlan, index: Int, library: List<Exercise>, rotation: Rotation = Rotation.NONE): WorkoutPlan? {
        val current = plan.force.getOrNull(index) ?: return null
        val selected = plan.settings.selected
        val used = plan.mainExercises.map { it.exercise.key }.toSet()
        val eqs = if (current.complement) listOf(Equipment.BODYWEIGHT) else selected
        val zones = plan.settings.activeZones
        val pool = library.filter { e -> e.forForceBlock && e.zone in zones && e.availableWith(selected) && !e.excluded && plan.settings.allows(e) && e.key !in used && eqs.any { it.accepts(e) } }
            .filter { !(it.unilateral && ForceBlock.unilateralTakenAround(plan.force, index)) }
        val movement = Movement.of(current.exercise)
        val candidates = pool.filter { Movement.of(it) == movement }.ifEmpty { pool }
        if (candidates.isEmpty()) return null
        val e = candidates.filter { it.id !in rotation.recentIds }.ifEmpty { candidates }.random(random)
        val eq = eqs.first { it.accepts(e) }
        val replaced = current.copy(exercise = e, equipment = eq, zone = e.zone, hardSlot = e.isHard)
        return plan.copy(force = plan.force.mapIndexed { i, x -> if (i == index) replaced else x })
    }

    /**
     * Bouton « Changer » : remplace un exercice par un autre de la même zone et du même niveau (pyramide)
     * ou de la même difficulté (alternance), pris dans le matériel coché et absent de la séance.
     * Renvoie null s'il n'existe aucune autre possibilité.
     */
    fun swap(plan: WorkoutPlan, block: Int, position: Int, library: List<Exercise>, rotation: Rotation = Rotation.NONE): WorkoutPlan? {
        if (plan.movementPattern) return MovementPatternGenerator(random).swap(plan, block, position, library, rotation)
        val current = plan.blocks[block][position]
        val used = plan.mainExercises.map { it.exercise.key }.toSet()
        if (plan.settings.mobility) {
            // Mobilité : un autre exercice tagué « mob » de la même catégorie, de la même zone si possible.
            val pool = library.filter { it.mob && it.category == current.exercise.category && it.key !in used && !it.excluded && it.availableWith(plan.settings.selected) }
            val candidates = pool.filter { it.zone == current.zone }.ifEmpty { pool }.ifEmpty { return null }
            val e = candidates.filter { it.id !in rotation.recentIds }.ifEmpty { candidates }.random(random)
            return plan.copy(blocks = plan.blocks.mapIndexed { b, list ->
                if (b != block) list else list.mapIndexed { p, x -> if (p == position) x.copy(exercise = e, zone = e.zone, level = e.level) else x }
            })
        }
        val selected = plan.settings.selected
        val exercises = library.filter { it.availableWith(selected) && !it.excluded && plan.settings.allows(it) }
        // Pyramide : même zone et niveau du bloc ; à défaut, niveau voisin (en dessous d'abord).
        // Alternance (ou séance d'avant la pyramide) : même zone et même difficulté.
        val level = current.targetLevel
        fun pool(eqs: List<Equipment>): List<Exercise> {
            val c = exercises.filter { e -> e.key !in used && e.zone == current.zone && eqs.any { it.accepts(e) } }
            if (plan.settings.circuitMode == CircuitMode.LIGHT) return c.filter { !it.isHard }
            if (current.level == 0) return c.filter { it.isHard == current.exercise.isHard }
            for (l in levelOrder(level).filter { abs(it - level) <= 1 }) {
                c.filter { it.level == l }.takeIf { it.isNotEmpty() }?.let { return it }
            }
            return emptyList()
        }
        var candidates = pool(selected)
        var complement = false
        if (candidates.isEmpty() && current.complement) {
            candidates = pool(listOf(Equipment.BODYWEIGHT))
            complement = true
        }
        if (candidates.isEmpty()) return null
        val fresh = candidates.filter { it.id !in rotation.recentIds }.ifEmpty { candidates }
        // Sangles : la hauteur des autres exercices aux sangles du bloc, s'il y en a une de libre.
        val blockHeight = plan.blocks[block].filterIndexed { p, _ -> p != position }.map { it.exercise.height }
            .filter { it != StrapHeight.NONE }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        val e = fresh.filter { blockHeight == null || it.height == StrapHeight.NONE || it.height == blockHeight }.ifEmpty { fresh }.random(random)
        val eq = (if (complement) listOf(Equipment.BODYWEIGHT) else selected).first { it.accepts(e) }
        val replaced = current.copy(exercise = e, equipment = eq, complement = complement)
        val blocks = plan.blocks.mapIndexed { b, list ->
            if (b != block) list else list.mapIndexed { p, x -> if (p == position) replaced else x }
        }
        return plan.copy(blocks = blocks)
    }
}
