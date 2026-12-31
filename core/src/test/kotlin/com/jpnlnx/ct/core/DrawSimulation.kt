package com.jpnlnx.ct.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlin.math.abs
import kotlin.random.Random

/**
 * Simulation du tirage : des réglages tirés au hasard (format, matériels et parts, zones, niveaux, durées,
 * bloc force, programme…) et des contrôles des règles du cahier des charges sur chaque séance générée.
 * Chaque écart est rangé sous une règle, avec un exemple, pour voir d'un coup tous les cas qui posent problème.
 */
object DrawSimulation {

    /** Bibliothèque et historique d'une sauvegarde de l'appli (format BlockT v5). */
    data class Backup(val exercises: List<Exercise>, val rotation: Rotation)

    fun readBackup(text: String): Backup {
        val root = Json.parseToJsonElement(text).jsonObject
        val lastDone = mutableMapOf<Long, Long>()
        val exercises = root.getValue("exercises").jsonArray.map { el ->
            val o = el.jsonObject
            fun s(k: String) = o[k]?.jsonPrimitive?.contentOrNull
            fun i(k: String) = o[k]?.jsonPrimitive?.intOrNull
            fun b(k: String) = o[k]?.jsonPrimitive?.booleanOrNull
            val id = o.getValue("id").jsonPrimitive.longOrNull!!
            o["lastDone"]?.jsonPrimitive?.longOrNull?.let { lastDone[id] = it }
            val name = s("name")!!
            val cat = Category.resolve(Category.fromCode(s("category")!!)!!, name)
            Exercise(
                id = id, name = name, category = cat, zone = Zone.fromNumber(i("zone")!!)!!, level = i("level")!!,
                unilateral = b("unilateral") ?: false, favorite = b("favorite") ?: false,
                block = if (cat.isRoutine) Block.CIRCUIT else Block.fromCode(s("block")), tooHard = i("tooHard") ?: 0,
                pattern = Pattern.fromCode(s("pattern")) ?: Pattern.NONE, pattern2 = Pattern.fromCode(s("pattern2")) ?: Pattern.NONE,
                mob = b("mob") ?: false,
            )
        }
        val sessions = root["sessions"]?.jsonArray.orEmpty().map { it.jsonObject }
            .sortedByDescending { it["startedAt"]?.jsonPrimitive?.longOrNull ?: 0L }
        val last = sessions.take(2).mapNotNull { s ->
            val plan = s["planJson"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            runCatching { SessionJson.decodePlan(plan) }.getOrNull()?.let { p ->
                (p.warmup + p.force.map { it.exercise } + p.blockExercises.map { it.exercise } + p.cooldown).map { it.id }
            }
        }
        return Backup(exercises, Rotation.from(last, lastDone))
    }

    /** Réglages tirés au hasard, comme l'accueil peut les produire. */
    fun randomSettings(r: Random): SessionSettings {
        val key = FormatKey.entries.random(r)
        val eqs = Equipment.entries.filter { r.nextInt(100) < 45 }.ifEmpty { listOf(Equipment.entries.random(r)) }
        // Parts par pas de 10 %, au moins 10 % chacun, total 100 %.
        val units = IntArray(eqs.size) { 1 }
        repeat(10 - eqs.size) { units[r.nextInt(eqs.size)]++ }
        val split = eqs.withIndex().associate { (i, e) -> e to units[i] * 10 }
        val zones = Zone.entries.filter { r.nextInt(100) < 60 }.toSet().ifEmpty { setOf(Zone.entries.random(r)) }
        val program = if (r.nextInt(4) == 0) {
            val weeks = 4 + r.nextInt(3)
            ProgramWeek(1 + r.nextInt(weeks), weeks, r.nextBoolean())
        } else null
        var s = SessionSettings(
            split = split,
            totalMinutes = listOf(10, 15, 20, 25, 30, 40, 45, 50, 60, 75, 90).random(r),
            effortSec = listOf(20, 30, 40, 45, 50, 60).random(r),
            transitionSec = listOf(0, 5, 10, 15, 20, 30).random(r),
            pauseSec = listOf(0, 15, 30, 45, 60, 90, 120).random(r),
            warmup = r.nextInt(4) != 0,
            circuitMode = CircuitMode.entries.random(r),
            exerciseChoice = ExerciseChoice.entries.random(r),
            forceEnabled = r.nextInt(3) == 0,
            forceMinutes = listOf(10, 15, 20, 25).random(r),
            forceExercises = 1 + r.nextInt(6),
            forceSets = 1 + r.nextInt(5),
            forceEffortSec = listOf(30, 40, 45).random(r),
            forceRestSec = listOf(30, 40, 60).random(r),
            forceDefaults = 2,
            format = key.format,
            amrapMinutes = 5 + r.nextInt(16),
            cooldown = CooldownMode.entries.random(r),
            zones = zones,
            movementBodyweight = r.nextBoolean(),
            formatDefaults = SessionSettings.FORMAT_DEFAULTS,
            // Options arrivées en décembre 2026 : mode appartement, finisher, durée d'échauffement.
            quiet = r.nextInt(5) == 0,
            finisher = r.nextInt(3) == 0,
            warmupMinutes = WARMUP_MINUTES.random(r),
        )
        if (key == FormatKey.MOVEMENT_PATTERN) s = s.withMovementPattern(true)
        return Program.apply(s, program)
    }

    /** Variante de bibliothèque : quelques favoris et quelques « Trop dur », pour passer par ces chemins aussi. */
    fun withMarks(library: List<Exercise>, r: Random): List<Exercise> = library.map {
        when (r.nextInt(30)) {
            0 -> it.copy(favorite = true)
            1 -> it.copy(tooHard = 1)
            2 -> it.copy(tooHard = 2)
            3 -> it.copy(tooHard = -2)
            4 -> it.copy(pausedUntil = Long.MAX_VALUE)
            else -> it
        }
    }

    class Report {
        val counts = sortedMapOf<String, Int>()
        val examples = mutableMapOf<String, MutableList<String>>()
        var sessions = 0

        fun add(rule: String, example: String) {
            counts[rule] = (counts[rule] ?: 0) + 1
            val ex = examples.getOrPut(rule) { mutableListOf() }
            if (ex.size < 3) ex += example
        }

        override fun toString() = buildString {
            appendLine("$sessions séances simulées, ${counts.values.sum()} écarts")
            for ((rule, n) in counts) {
                appendLine("- $rule : $n")
                examples[rule]?.forEach { appendLine("    · $it") }
            }
        }
    }

    fun describe(s: SessionSettings) = buildString {
        append(s.formatKey).append(' ')
        append(s.split.entries.joinToString("/") { "${it.key}:${it.value}" })
        append(" zones=").append(s.activeZones.joinToString(",") { it.name.take(2) })
        append(" ").append(s.circuitMode).append(' ').append(s.exerciseChoice)
        append(" ${s.totalMinutes}min ${s.effortSec}/${s.transitionSec}/${s.pauseSec}")
        if (s.forceActive) append(" force=${s.forceExercises}x${s.forceSets}/${s.forceMinutes}min")
        if (!s.warmup) append(" sans-échauffement")
        append(" calme=").append(s.cooldown)
        s.program?.let { append(" prog=${it.week}/${it.weeks}${if (it.progression) "" else "-plat"}") }
        if (s.movementPattern && !s.movementBodyweight) append(" sans-PdC")
        if (s.quiet) append(" appartement")
        if (s.finisher) append(" finisher")
        if (s.warmup) append(" échauffement=${s.warmupMinutes}min")
    }

    /** Génère [n] séances et contrôle chacune. */
    fun run(library: List<Exercise>, rotation: Rotation, n: Int, seed: Int, marks: Boolean = false, dump: Set<Int> = emptySet(), out: StringBuilder? = null): Report {
        val report = Report()
        val r = Random(seed)
        repeat(n) { k ->
            val s = randomSettings(r)
            val lib = if (marks) withMarks(library, r) else library
            val label = "#$k ${describe(s)}"
            report.sessions++
            val plan = try {
                SessionGenerator(Random(seed * 100_003 + k)).generate(lib, s, rotation)
            } catch (e: Throwable) {
                report.add("Exception", "$label : $e")
                return@repeat
            }
            if (k in dump) {
                out?.appendLine(label)
                plan.force.forEach { out?.appendLine("  F ${it.exercise.name} ${it.equipment} z${it.exercise.zone.number} n${it.exercise.level}${if (it.complement) " compl" else ""}") }
                plan.blocks.forEachIndexed { bi, bl -> bl.forEach { out?.appendLine("  B$bi n${it.level} ${it.exercise.name} ${it.equipment} z${it.exercise.zone.number} n${it.exercise.level}${if (it.complement) " compl" else ""}${if (it.exercise.favorite) " fav" else ""}") } }
            }
            check(plan, lib, rotation, label, report)
        }
        return report
    }

    fun check(plan: WorkoutPlan, library: List<Exercise>, rotation: Rotation, label: String, report: Report) {
        val s = plan.settings
        val selected = s.selected
        fun add(rule: String, detail: String) = report.add(rule, "$label : $detail")
        fun name(p: PlannedExercise) = "${p.exercise.name} (${p.exercise.category.code} z${p.exercise.zone.number} n${p.exercise.level})"

        // Échauffement et retour au calme : catégorie, matériel coché, pas de doublon.
        plan.warmup.forEach { e ->
            if (e.category != Category.WARMUP) add("Échauffement : catégorie", e.name)
            if (!e.availableWith(selected)) add("Échauffement : matériel non coché", e.name)
            if (e.excluded) add("Échauffement : exercice exclu (Trop dur)", e.name)
        }
        if (plan.warmup.size != plan.warmup.distinctBy { it.key }.size) add("Échauffement : doublon", plan.warmup.map { it.name }.toString())
        if (s.warmup && !s.mobility && plan.warmup.isEmpty()) add("Échauffement : coché mais vide", "")
        if (s.warmup && !s.mobility && plan.warmup.size > s.warmupCount) add("Échauffement : plus d'exercices que la durée réglée", "${plan.warmup.size} pour ${s.warmupMinutes} min")
        if (s.warmup && !s.mobility && plan.warmup.isNotEmpty() && plan.warmup.size < s.warmupCount) {
            report.add("Info : échauffement plus court que réglé (pas assez d'exercices d'échauffement)", "$label : ${plan.warmup.size} pour ${s.warmupMinutes} min")
        }

        // Mode appartement : aucun exercice avec saut ou impact, nulle part dans la séance.
        if (s.quiet) {
            (plan.warmup + plan.cooldown + (plan.force + plan.blockExercises + listOfNotNull(plan.finisher)).map { it.exercise })
                .filter { it.impact }.forEach { add("Mode appartement : exercice avec impact", it.name) }
        }

        // Finisher : seulement s'il est actif, hors deload ; exercice ni exclu, ni repris de la séance, ni unilatéral.
        plan.finisher?.let { f ->
            if (!s.finisherActive) add("Finisher : présent sans être actif", f.exercise.name)
            if (s.program?.deload == true) add("Finisher : présent en semaine de deload", f.exercise.name)
            if (f.exercise.excluded) add("Finisher : exercice exclu", f.exercise.name)
            if (f.exercise.unilateral) add("Finisher : exercice unilatéral", f.exercise.name)
            if (f.exercise.category.isRoutine) add("Finisher : échauffement ou étirement", f.exercise.name)
            if (!f.equipment.accepts(f.exercise)) add("Finisher : matériel incohérent", f.exercise.name)
            if (f.equipment !in selected && !(f.equipment == Equipment.BODYWEIGHT && f.complement)) add("Finisher : matériel non coché", f.exercise.name)
            if (f.exercise.key in (plan.force + plan.blockExercises).map { it.exercise.key }) add("Finisher : exercice déjà dans la séance", f.exercise.name)
        }
        if (s.finisherActive && s.program?.deload != true && plan.finisher == null && plan.blockExercises.isNotEmpty()) {
            report.add("Info : finisher demandé, aucun exercice ne convient", label)
        }
        plan.cooldown.forEach { e ->
            if (e.category != Category.COOLDOWN) add("Retour au calme : catégorie", e.name)
            if (!e.availableWith(selected)) add("Retour au calme : matériel non coché", e.name)
            if (e.excluded) add("Retour au calme : exercice exclu (Trop dur)", e.name)
        }
        if (plan.cooldown.size != plan.cooldown.distinctBy { it.key }.size) add("Retour au calme : doublon", plan.cooldown.map { it.name }.toString())

        // Durée prévue face à la durée réglée.
        val est = runCatching { plan.estimatedSeconds() }.getOrElse { add("Durée : calcul impossible", it.toString()); null }
        if (est != null) {
            val total = s.totalMinutes * 60
            val over = est - total
            // Tolérance : un bloc (ou un exercice Tabata / un tour) peut dépasser un peu ; au-delà de 3 min, signalé.
            // Au moins un bloc (un exercice en Tabata, un tour en Movement Pattern) : une séance très courte peut déborder.
            // Une pyramide compte 8 efforts, soit 2 blocs de 4.
            val minimal = plan.blocks.size <= (if (s.format == WorkoutFormat.PYRAMID) 2 else 1) && plan.force.isEmpty()
            if (over > 180) {
                val rule = "Durée : dépasse de plus de 3 min"
                if (minimal) report.add("Info : $rule (un seul bloc, durée trop courte pour le format)", "$label : prévu ${est / 60} min ${est % 60} s pour ${s.totalMinutes} min")
                else add("$rule (${s.formatKey})", "prévu ${est / 60} min ${est % 60} s pour ${s.totalMinutes} min")
            }
            // Mobilité : la séance s'arrête quand les exercices tagués « mob » sont épuisés (pas de répétition).
            if (est < total / 2 && total >= 20 * 60) report.add("Info : durée prévue moins de la moitié", "$label : prévu ${est / 60} min pour ${s.totalMinutes} min")
        }

        if (s.mobility) { checkMobility(plan, ::add); return }

        val available = library.filter { it.availableWith(selected) && !it.excluded && s.allows(it) && !it.category.isRoutine }
        val forceKeys = plan.force.map { it.exercise.key }.toSet()

        // Bloc force.
        plan.force.forEach { p ->
            if (!p.exercise.forForceBlock) add("Force : exercice non Force ou niveau 1-2", name(p))
            if (p.exercise.zone !in s.activeZones) add("Force : zone non cochée", name(p))
            if (!p.equipment.accepts(p.exercise)) add("Force : matériel incohérent", name(p))
            if (!p.exercise.availableWith(selected)) add("Force : matériel du nom non coché", name(p))
            if (p.equipment !in selected && !(p.equipment == Equipment.BODYWEIGHT && p.complement)) add("Force : matériel non coché", name(p))
            if (p.complement) {
                val own = available.filter { e -> e.forForceBlock && e.zone == p.exercise.zone && selected.any { it.accepts(e) } && e.key !in forceKeys }
                // Un exercice Force de la zone, mais pas du mouvement voulu (Bar seule : pas de poussée) : le tri-set garde son mouvement.
                val sameMove = own.filter { Movement.of(it) == Movement.of(p.exercise) }
                val unilateralTaken = ForceBlock.unilateralTakenAround(plan.force, plan.force.indexOf(p))
                if (sameMove.isNotEmpty() && unilateralTaken && sameMove.all { it.unilateral }) {
                    report.add("Info : bloc force, seul un unilatéral du matériel coché pour le mouvement, tri-set qui en a déjà un", "$label : ${name(p)}")
                } else if (sameMove.isNotEmpty()) add("Force : Poids du corps non coché alors que le matériel coché a un exercice Force du même mouvement", "${name(p)}, restants ${own.filter { Movement.of(it) == Movement.of(p.exercise) }.take(3).map { it.name }}")
                else if (own.isNotEmpty()) report.add("Info : bloc force, mouvement absent du matériel coché complété au poids du corps", "$label : ${name(p)}")
            }
        }
        if (plan.force.size != plan.force.distinctBy { it.exercise.key }.size) add("Force : doublon", plan.force.map { it.exercise.name }.toString())
        if (!s.forceActive && plan.force.isNotEmpty()) add("Force : bloc présent sans être actif", "")
        if (s.program?.deload == true) {
            (plan.force + plan.blockExercises).filter { it.exercise.level >= 4 }.forEach { add("Programme : niveau 4 en deload", name(it)) }
        }

        val list = plan.blockExercises
        if (list.isEmpty()) { add("Partie principale vide", ""); return }
        list.forEach { p ->
            if (p.exercise.category.isRoutine) add("Échauffement ou étirement dans la partie principale", name(p))
            if (!p.equipment.accepts(p.exercise)) add("Matériel annoncé différent de celui de l'exercice", "${name(p)} annoncé ${p.equipment}")
            if (!p.exercise.availableWith(selected)) add("Exercice demandant un matériel non coché (nom)", name(p))
            if (p.exercise.excluded) add("Exercice exclu (Trop dur) tiré", name(p))
            if (p.exercise.key in forceKeys) add("Exercice du bloc force repris dans le circuit", name(p))
            if (p.equipment !in selected && p.equipment != Equipment.BODYWEIGHT) add("Matériel non coché (hors Poids du corps)", name(p))
            if (p.equipment !in selected && p.equipment == Equipment.BODYWEIGHT && !p.complement) add("Poids du corps non coché sans marque complément", name(p))
        }

        if (s.movementPattern) { checkMovementPattern(plan, available, ::add); return }

        // Taille des blocs : 4, sauf le dernier en Tabata.
        plan.blocks.forEachIndexed { b, block ->
            if (block.size != SessionGenerator.BLOCK_SIZE && !(s.format == WorkoutFormat.TABATA && b == plan.blocks.lastIndex)) {
                add("Bloc de ${block.size} exercices", "bloc ${b + 1}/${plan.blocks.size}")
            }
        }

        val zones = s.activeZones
        val light = s.circuitMode == CircuitMode.LIGHT
        val alternate = s.circuitMode == CircuitMode.ALTERNATE
        fun inSelected(e: Exercise) = selected.any { it.accepts(e) }
        fun pool(zone: Zone) = available.filter { it.zone == zone && inSelected(it) && it.key !in forceKeys }
        val inPlan = list.map { it.exercise.key }.toSet()
        val occurrences = list.groupingBy { it.exercise.key }.eachCount()
        // Première place tirée de chaque exercice : celle du favori placé d'avance, sinon la première de la séance
        // (les autres places sont tirées dans l'ordre).
        val firstDrawn = mutableMapOf<String, Int>()
        list.forEachIndexed { i, p ->
            val zone = zones[i % zones.size]
            val hardSlot = SessionGenerator.isHardSlot(i / SessionGenerator.BLOCK_SIZE, i % SessionGenerator.BLOCK_SIZE)
            val favoritePlace = p.exercise.favorite && s.exerciseChoice == ExerciseChoice.FAVORITES && p.exercise.zone == zone &&
                when { light -> !p.exercise.isHard; alternate -> p.exercise.isHard == hardSlot; else -> p.exercise.level == p.level }
            if (favoritePlace && p.exercise.key !in firstDrawn) firstDrawn[p.exercise.key] = i
        }
        list.forEachIndexed { i, p -> firstDrawn.putIfAbsent(p.exercise.key, i) }
        val seen = mutableMapOf<String, Int>()
        list.forEachIndexed { i, p ->
            val zone = zones[i % zones.size]
            val block = i / SessionGenerator.BLOCK_SIZE
            val position = i % SessionGenerator.BLOCK_SIZE
            val own = pool(zone)
            // Exercices du matériel coché pour la zone, absents de toute la séance.
            val unused = own.filter { it.key !in inPlan }
            if (p.exercise.zone != zone) {
                add("Zone différente de la place", "${name(p)} sur une place ${zone.name}, ${own.size} exercices du matériel coché dans la zone")
            }
            val hardSlot = when {
                light -> false
                alternate -> SessionGenerator.isHardSlot(block, position)
                else -> null
            }
            val fits: (Exercise) -> Boolean = when {
                light -> { e -> !e.isHard }
                alternate -> { e -> e.isHard == hardSlot }
                else -> { e -> abs(e.level - p.level) <= 1 }
            }
            if (light && p.exercise.isHard) add("Light : exercice difficile", name(p))
            if (alternate && hardSlot == false && p.exercise.isHard) add("Alternance : difficile sur une place facile", name(p))
            if (alternate && hardSlot == true && !p.exercise.isHard) {
                val sameEq = unused.filter { it.isHard && p.equipment.accepts(it) }
                if (sameEq.isNotEmpty()) add("Alternance : facile sur une place difficile alors que son matériel a un difficile inédit", "${name(p)}, inédits ${sameEq.take(3).map { it.name }}")
            }
            if (!light && !alternate && p.level in 1..4 && abs(p.exercise.level - p.level) > 1) {
                val near = unused.filter { abs(it.level - p.level) <= 1 }
                if (near.isNotEmpty()) add("Pyramide : niveau à plus de 1 du bloc alors qu'un inédit du bon niveau restait", "${name(p)} sur un bloc niveau ${p.level}, inédits ${near.take(3).map { "${it.name} n${it.level}" }}")
                else if (own.any { abs(it.level - p.level) <= 1 }) add("Pyramide : niveau éloigné alors que le matériel coché a le bon niveau à répéter", "${name(p)} sur un bloc niveau ${p.level}")
            }
            if (p.complement) {
                if (own.isNotEmpty()) {
                    val adapted = own.filter(fits)
                    if (adapted.isNotEmpty()) add("Complément Poids du corps alors que le matériel coché a un exercice adapté (répétable)", "${name(p)}, adaptés ${adapted.take(3).map { it.name }}")
                    // Light Training : jamais de difficile, même en complément ; sans facile du matériel coché dans la
                    // zone, le facile au poids du corps est le repli prévu.
                    else if (light) report.add("Info : Light, complément Poids du corps faute de facile du matériel coché dans la zone", "$label : ${name(p)}")
                    else add("Complément Poids du corps alors que le matériel coché a des exercices de la zone, mais pas de la bonne difficulté", "${name(p)}, zone ${zone.name} : ${own.take(3).map { "${it.name} n${it.level}" }}")
                }
            } else if (p.equipment in selected && !inSelected(p.exercise)) {
                add("Exercice hors matériel coché sans marque complément", name(p))
            }
            // Un exercice présent plusieurs fois : chaque place tirée (pas celle d'un favori placé d'avance) devait
            // être à court d'inédits adaptés.
            if (occurrences.getValue(p.exercise.key) > 1 && firstDrawn[p.exercise.key] != i) {
                val fresh = unused.filter(fits)
                if (fresh.isNotEmpty()) add("Répétition alors qu'il reste des exercices inédits adaptés", "${name(p)} répété, jamais tirés ${fresh.take(3).map { "${it.name} n${it.level}" }}")
            }
            seen[p.exercise.key] = (seen[p.exercise.key] ?: 0) + 1
            // Rotation : récent alors qu'un non récent du même matériel, au même niveau (ou même difficulté), n'est pas dans la séance.
            if (p.exercise.id in rotation.recentIds && !p.exercise.favorite) {
                val same: (Exercise) -> Boolean = if (light || alternate) { e -> e.isHard == p.exercise.isHard } else { e -> e.level == p.exercise.level }
                val fresh = unused.filter { p.equipment.accepts(it) && same(it) && it.id !in rotation.recentIds }
                if (fresh.isNotEmpty()) add("Rotation : exercice récent alors qu'un non récent équivalent n'est pas tiré", "${name(p)}, non récents ${fresh.take(3).map { it.name }}")
            }
        }
        if (list.map { it.exercise.key }.toSet().size != list.map { it.exercise.id }.toSet().size) add("Noms quasi identiques dans la séance", "")

        // Répartition entre matériels : écart à la part prévue.
        val main = list.size
        val targets = Split.allocate(s.split, if (s.format == WorkoutFormat.TABATA) main else main)
        for (eq in selected) {
            val got = list.count { it.equipment == eq }
            val want = targets[eq] ?: 0
            val slotZones = list.indices.map { zones[it % zones.size] }.toSet()
            // Light Training : seuls les faciles comptent.
            val canServe = slotZones.any { z -> available.any { eq.accepts(it) && it.zone == z && !(light && it.isHard) } }
            if (want > 0 && got == 0 && canServe) {
                // Séance de quelques exercices : les favoris d'un autre matériel peuvent avoir pris les seules places qu'il pouvait tenir.
                if (main <= 8 && list.any { it.exercise.favorite }) report.add("Info : matériel absent d'une courte séance, places prises par des favoris", "$label : $eq prévu $want")
                else add("Répartition : matériel coché absent de la séance", "$eq prévu $want")
            }
            if (canServe && abs(got - want) >= maxOf(2, (main + 4) / 5)) {
                report.add("Info : répartition éloignée de la part prévue", "$label : $eq $got au lieu de $want sur $main")
            }
        }
    }

    private fun checkMobility(plan: WorkoutPlan, add: (String, String) -> Unit) {
        val list = plan.blockExercises
        if (list.isEmpty()) add("Mobilité : séance vide", "")
        list.forEach { p ->
            if (!p.exercise.mob) add("Mobilité : exercice non tagué mob", p.exercise.name)
            if (!p.exercise.availableWith(plan.settings.selected)) add("Mobilité : matériel non coché", p.exercise.name)
            if (p.exercise.excluded) add("Mobilité : exercice exclu", p.exercise.name)
        }
        if (list.size != list.distinctBy { it.exercise.key }.size) add("Mobilité : doublon", list.map { it.exercise.name }.toString())
    }

    private fun checkMovementPattern(plan: WorkoutPlan, available: List<Exercise>, add: (String, String) -> Unit) {
        val s = plan.settings
        val equipment = s.selected
        val seen = mutableSetOf<String>()
        val inPlan = plan.blockExercises.map { it.exercise.key }.toSet()
        plan.blocks.forEachIndexed { r, round ->
            round.forEachIndexed { k, p ->
                val pattern = Pattern.ROUND[k]
                if (p.pattern != pattern) add("MP : schéma de place décalé", "tour ${r + 1} place ${k + 1}")
                val last = r == plan.blocks.lastIndex
                val own = available.filter { e -> equipment.any { it.accepts(e) } && e.hasPattern(pattern) && !(last && MovementPattern.excludedFromLastRound(e)) }
                if (!p.exercise.hasPattern(pattern) && own.isNotEmpty()) add("MP : exercice d'un autre schéma alors que le matériel en a", "${p.exercise.name} sur $pattern")
                if (last && MovementPattern.excludedFromLastRound(p.exercise) && own.isNotEmpty()) add("MP : niveau 4 ou explosif au dernier tour", p.exercise.name)
                if (p.equipment !in equipment) add("MP : matériel hors matériels imposés", "${p.exercise.name} ${p.equipment}")
                if (p.exercise.key in seen && own.any { it.key !in inPlan }) add("MP : répétition alors que le schéma a d'autres exercices", "${p.exercise.name} sur $pattern")
                seen += p.exercise.key
            }
        }
    }
}
