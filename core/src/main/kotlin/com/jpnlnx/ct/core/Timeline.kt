package com.jpnlnx.ct.core

enum class PhaseType { GET_READY, WARMUP, EFFORT, TRANSITION, PAUSE, REST, AMRAP, FOR_TIME, COOLDOWN }

data class Phase(
    val type: PhaseType,
    val durationSec: Int,
    /** Exercice en cours (effort, échauffement, étirement) ; null pendant transitions et pauses. */
    val exercise: Exercise? = null,
    /** Exercice suivant, annoncé pendant la phase. */
    val next: Exercise? = null,
    /** Index du bloc (0…), -1 pour l'échauffement et la préparation. */
    val block: Int = -1,
    val position: Int = -1,
    /** Partie de la séance : une transition appartient à la partie qui suit. */
    val section: Section = Section.CIRCUIT,
    /** Bloc force : numéro de la série (1…), 0 ailleurs. */
    val set: Int = 0,
    /** Tabata : tour (1 à 8) ; EMOM : minute du bloc (1 à 12) ; HIIT : tour du bloc (1 à 2) ; 0 ailleurs. */
    val round: Int = 0,
    val rounds: Int = 0,
    /** AMRAP : les exercices du bloc, à enchaîner en boucle. */
    val group: List<Exercise> = emptyList(),
    /** Format de la partie principale à laquelle appartient la phase. */
    val format: WorkoutFormat = WorkoutFormat.CIRCUIT,
    /**
     * Movement Pattern : schéma de la place ([block] = tour, [position] = place dans le tour). Une transition porte
     * le tour, la place et le schéma de l'exercice qui suit. NONE dans les autres formats.
     */
    val pattern: Pattern = Pattern.NONE,
    /**
     * Hauteur à laquelle régler les sangles pendant cette phase (transition, pause, repos, préparation), avant
     * l'exercice aux sangles qui suit ; NONE s'il n'y a rien à régler (voir [Straps.mark]).
     */
    val straps: StrapHeight = StrapHeight.NONE,
    /** La hauteur change par rapport au dernier exercice aux sangles (transition allongée à 30 s). */
    val strapsChange: Boolean = false,
    /** Phase du finisher (Tabata de fin de circuit), son temps d'approche compris. */
    val finisher: Boolean = false,
)

object Timeline {
    const val GET_READY_SEC = 10
    const val WORKOUT_COMPLETE = "Workout complete"

    /** En dessous, l'annonce « Halfway » se chevaucherait avec le départ et le compte à rebours. */
    const val HALFWAY_MIN_SEC = 10

    /** Le conseil technique n'est pas dit avant cette seconde (le nom de l'exercice est en cours). */
    const val CUE_MIN_START = 3
    /** Durée laissée au conseil technique avant l'annonce suivante. */
    const val CUE_SPOKEN_SEC = 2
    /** « Switch in 3 » ne commence pas avant cette seconde, pour laisser finir le départ. */
    const val SWITCH_MIN_START = 3
    /** « Keep it up! » : écart minimal après « Halfway! » et durée laissée pour le dire avant le 3, 2, 1. */
    const val KEEP_IT_UP_GAP_SEC = 2
    const val KEEP_IT_UP_SPOKEN_SEC = 2

    /**
     * Enchaînement complet : préparation, échauffement (exercices de 30 s sans pause), bloc force (tri-sets
     * enchaînés en rotation, effort / repos après chaque exercice), puis la partie principale selon le format
     * (circuit, Tabata, EMOM, AMRAP, pyramide, HIIT) et le retour au calme (étirements enchaînés).
     */
    fun build(plan: WorkoutPlan): List<Phase> = Straps.extend(Straps.mark(phasesOf(plan)))

    internal fun phasesOf(plan: WorkoutPlan): List<Phase> {
        val s = plan.settings
        val phases = mutableListOf<Phase>()
        val firstForce = plan.force.firstOrNull()?.exercise
        val firstBlock = plan.blocks.firstOrNull()?.firstOrNull()?.exercise
        val firstMain = firstForce ?: firstBlock
        val firstCooldown = plan.cooldown.firstOrNull()
        phases += Phase(PhaseType.GET_READY, GET_READY_SEC, next = plan.warmup.firstOrNull() ?: firstMain ?: firstCooldown,
            section = if (plan.warmup.isNotEmpty()) Section.WARMUP else if (firstForce != null) Section.FORCE else Section.CIRCUIT)
        plan.warmup.forEachIndexed { i, e ->
            phases += Phase(PhaseType.WARMUP, SessionGenerator.WARMUP_SEC, e, plan.warmup.getOrNull(i + 1) ?: firstMain,
                position = i, section = Section.WARMUP)
        }
        if (plan.warmup.isNotEmpty() && firstMain != null) {
            phases += Phase(PhaseType.TRANSITION, maxOf(s.transitionSec, GET_READY_SEC), next = firstMain,
                section = if (firstForce != null) Section.FORCE else Section.CIRCUIT)
        }
        if (firstForce != null) {
            // Tri-sets : chaque groupe de 3 exercices est enchaîné en rotation pendant forceSets tours,
            // avec un repos après chaque exercice.
            val steps = mutableListOf<Pair<Int, Int>>() // (index dans plan.force, tour)
            var start = 0
            for (group in ForceBlock.groups(plan)) {
                for (set in 1..plan.forceSets) group.indices.forEach { steps += (start + it) to set }
                start += group.size
            }
            steps.forEachIndexed { k, (i, set) ->
                val pe = plan.force[i]
                val nextStep = steps.getOrNull(k + 1)
                val next = nextStep?.let { plan.force[it.first].exercise } ?: firstBlock
                phases += Phase(PhaseType.EFFORT, s.forceEffortSec, pe.exercise, next, position = i, section = Section.FORCE, set = set)
                if (nextStep != null) {
                    if (s.forceRestSec > 0) {
                        phases += Phase(PhaseType.REST, s.forceRestSec, next = next, position = nextStep.first, section = Section.FORCE, set = nextStep.second)
                    }
                } else if (firstBlock != null) {
                    phases += Phase(PhaseType.TRANSITION, ForceBlock.transitionSec(s), next = firstBlock, block = 0, section = Section.CIRCUIT)
                }
            }
        }
        when {
            plan.movementPattern -> movementPattern(plan, phases)
            plan.format == WorkoutFormat.CIRCUIT || plan.format == WorkoutFormat.ENDURANCE -> circuit(plan, phases)
            plan.format == WorkoutFormat.TABATA -> tabata(plan, phases)
            plan.format == WorkoutFormat.EMOM -> emom(plan, phases)
            plan.format == WorkoutFormat.AMRAP -> amrap(plan, phases)
            plan.format == WorkoutFormat.PYRAMID -> pyramid(plan, phases)
            plan.format == WorkoutFormat.HIIT -> hiit(plan, phases)
            plan.format == WorkoutFormat.MOBILITY -> mobility(plan, phases)
            plan.format == WorkoutFormat.FOR_TIME -> forTime(plan, phases)
        }
        finisher(plan, phases)
        if (firstCooldown != null) {
            if (phases.size > 1) {
                phases += Phase(PhaseType.TRANSITION, maxOf(s.transitionSec, GET_READY_SEC), next = firstCooldown, section = Section.COOLDOWN)
            }
            plan.cooldown.forEachIndexed { i, e ->
                phases += Phase(PhaseType.COOLDOWN, cooldownSeconds(e), e, plan.cooldown.getOrNull(i + 1), position = i, section = Section.COOLDOWN)
            }
        }
        return phases
    }

    /** Étirement : 30 s, ou 30 s de chaque côté s'il est unilatéral. */
    fun cooldownSeconds(e: Exercise): Int = if (e.unilateral) 2 * SessionGenerator.COOLDOWN_SEC else SessionGenerator.COOLDOWN_SEC

    /** Pour chaque bloc, effort / transition ×4 et pause entre blocs (sans pause réglée, une transition). */
    private fun circuit(plan: WorkoutPlan, phases: MutableList<Phase>) {
        val s = plan.settings
        plan.blocks.forEachIndexed { b, block ->
            block.forEachIndexed { p, pe ->
                val next = block.getOrNull(p + 1)?.exercise ?: plan.blocks.getOrNull(b + 1)?.firstOrNull()?.exercise
                phases += Phase(PhaseType.EFFORT, s.effortSec, pe.exercise, next ?: plan.finisher?.exercise ?: plan.cooldown.firstOrNull(), b, p)
                if (next == null) return@forEachIndexed
                if (p == block.lastIndex && s.pauseSec > 0) {
                    phases += Phase(PhaseType.PAUSE, s.pauseSec, next = next, block = b, position = p)
                } else if (s.transitionSec > 0) {
                    phases += Phase(PhaseType.TRANSITION, s.transitionSec, next = next, block = b, position = p)
                }
            }
        }
    }

    /**
     * Movement Pattern : tours de 9 exercices enchaînés, effort puis transition, y compris d'un tour à l'autre
     * (durée d'un tour = 9 × (effort + transition)).
     */
    private fun movementPattern(plan: WorkoutPlan, phases: MutableList<Phase>) {
        val s = plan.settings
        val all = plan.blocks.flatMapIndexed { b, block -> block.mapIndexed { p, pe -> Triple(b, p, pe) } }
        all.forEachIndexed { k, (b, p, pe) ->
            val next = all.getOrNull(k + 1)
            phases += Phase(PhaseType.EFFORT, s.effortSec, pe.exercise, next?.third?.exercise ?: plan.cooldown.firstOrNull(), b, p, pattern = pe.pattern)
            if (next != null && s.transitionSec > 0) {
                phases += Phase(PhaseType.TRANSITION, s.transitionSec, next = next.third.exercise, block = next.first, position = next.second,
                    pattern = next.third.pattern)
            }
        }
    }

    /**
     * Finisher : temps d'approche (la pause entre blocs, ou la transition), puis 8 tours de 20 s d'effort et 10 s de
     * repos sur le même exercice. Ses phases portent le numéro de bloc qui suit le dernier bloc.
     */
    private fun finisher(plan: WorkoutPlan, phases: MutableList<Phase>) {
        val f = plan.finisher?.exercise ?: return
        val s = plan.settings
        val b = plan.blocks.size
        if (phases.size > 1) {
            phases += Phase(if (s.pauseSec > 0) PhaseType.PAUSE else PhaseType.TRANSITION, Finisher.leadInSec(s), next = f,
                block = b, position = 0, finisher = true)
        }
        for (r in 1..Formats.TABATA_ROUNDS) {
            val last = r == Formats.TABATA_ROUNDS
            phases += Phase(PhaseType.EFFORT, Formats.TABATA_WORK, f, if (last) plan.cooldown.firstOrNull() else f, b, 0,
                round = r, rounds = Formats.TABATA_ROUNDS, format = WorkoutFormat.TABATA, finisher = true)
            if (!last) phases += Phase(PhaseType.REST, Formats.TABATA_REST, next = f, block = b, position = 0,
                round = r + 1, rounds = Formats.TABATA_ROUNDS, format = WorkoutFormat.TABATA, finisher = true)
        }
    }

    /** Tabata : par exercice, 8 tours de 20 s d'effort et 10 s de repos ; 1 min de repos entre exercices. */
    private fun tabata(plan: WorkoutPlan, phases: MutableList<Phase>) {
        val all = plan.blocks.flatMapIndexed { b, block -> block.mapIndexed { p, pe -> Triple(b, p, pe.exercise) } }
        all.forEachIndexed { k, (b, p, e) ->
            val next = all.getOrNull(k + 1)?.third
            for (r in 1..Formats.TABATA_ROUNDS) {
                val last = r == Formats.TABATA_ROUNDS
                phases += Phase(PhaseType.EFFORT, Formats.TABATA_WORK, e, if (last) next ?: plan.cooldown.firstOrNull() else e, b, p,
                    round = r, rounds = Formats.TABATA_ROUNDS, format = WorkoutFormat.TABATA)
                if (!last) phases += Phase(PhaseType.REST, Formats.TABATA_REST, next = e, block = b, position = p,
                    round = r + 1, rounds = Formats.TABATA_ROUNDS, format = WorkoutFormat.TABATA)
            }
            if (next != null) phases += Phase(PhaseType.PAUSE, Formats.TABATA_BREAK, next = next, block = b, position = p, format = WorkoutFormat.TABATA)
        }
    }

    /**
     * EMOM : chaque minute un exercice, 40 s d'effort puis 20 s de récupération ; les 4 exercices du bloc enchaînés
     * 3 fois ; pause entre blocs s'il y en a une de réglée.
     */
    private fun emom(plan: WorkoutPlan, phases: MutableList<Phase>) {
        val s = plan.settings
        plan.blocks.forEachIndexed { b, block ->
            val minutes = block.size * Formats.EMOM_ROUNDS
            val nextBlock = plan.blocks.getOrNull(b + 1)?.firstOrNull()?.exercise
            for (m in 0 until minutes) {
                val p = m % block.size
                val nextInBlock = if (m + 1 < minutes) block[(m + 1) % block.size].exercise else null
                val next = nextInBlock ?: nextBlock
                phases += Phase(PhaseType.EFFORT, Formats.EMOM_WORK, block[p].exercise, next ?: plan.cooldown.firstOrNull(), b, p,
                    round = m + 1, rounds = minutes, format = WorkoutFormat.EMOM)
                // Récupération jusqu'à la minute suivante (pas après la dernière minute de la séance).
                if (next != null) phases += Phase(PhaseType.REST, Formats.EMOM_REST, next = next, block = b, position = p,
                    round = m + 1, rounds = minutes, format = WorkoutFormat.EMOM)
            }
            if (nextBlock != null && s.pauseSec > 0) {
                phases += Phase(PhaseType.PAUSE, s.pauseSec, next = nextBlock, block = b, position = block.lastIndex, format = WorkoutFormat.EMOM)
            }
        }
    }

    /**
     * HIIT : les 4 exercices du bloc faits 2 fois, effort puis récupération (temps d'effort et de transition réglés) ;
     * pause entre blocs (sans pause réglée, une récupération).
     */
    private fun hiit(plan: WorkoutPlan, phases: MutableList<Phase>) {
        val s = plan.settings
        plan.blocks.forEachIndexed { b, block ->
            val steps = block.size * Formats.HIIT_ROUNDS
            val nextBlock = plan.blocks.getOrNull(b + 1)?.firstOrNull()?.exercise
            for (k in 0 until steps) {
                val p = k % block.size
                val nextInBlock = if (k + 1 < steps) block[(k + 1) % block.size].exercise else null
                phases += Phase(PhaseType.EFFORT, s.effortSec, block[p].exercise, nextInBlock ?: nextBlock ?: plan.cooldown.firstOrNull(), b, p,
                    round = k / block.size + 1, rounds = Formats.HIIT_ROUNDS, format = WorkoutFormat.HIIT)
                if (nextInBlock != null && s.transitionSec > 0) {
                    phases += Phase(PhaseType.REST, s.transitionSec, next = nextInBlock, block = b, position = p,
                        round = (k + 1) / block.size + 1, rounds = Formats.HIIT_ROUNDS, format = WorkoutFormat.HIIT)
                }
            }
            val gap = Formats.hiitBetween(s)
            if (nextBlock != null && gap > 0) {
                phases += Phase(PhaseType.PAUSE, gap, next = nextBlock, block = b, position = block.lastIndex, format = WorkoutFormat.HIIT)
            }
        }
    }

    /** Mobilité : mobilité articulaire puis étirements enchaînés par la transition, sans pause. */
    private fun mobility(plan: WorkoutPlan, phases: MutableList<Phase>) {
        val s = plan.settings
        val all = plan.blocks.flatMapIndexed { b, block -> block.mapIndexed { p, pe -> Triple(b, p, pe.exercise) } }
        all.forEachIndexed { k, (b, p, e) ->
            val next = all.getOrNull(k + 1)
            phases += Phase(PhaseType.EFFORT, Mobility.seconds(e, s), e, next?.third, b, p, format = WorkoutFormat.MOBILITY)
            if (next != null && s.transitionSec > 0) {
                phases += Phase(PhaseType.TRANSITION, s.transitionSec, next = next.third, block = next.first, position = next.second,
                    format = WorkoutFormat.MOBILITY)
            }
        }
    }

    /**
     * For Time : un bloc = une phase plafonnée à 10 min ; ses 4 exercices, faits 3 fois, défilent avec le bouton
     * « Fait » (voir [ForTime]). Pause entre blocs.
     */
    private fun forTime(plan: WorkoutPlan, phases: MutableList<Phase>) {
        val s = plan.settings
        plan.blocks.forEachIndexed { b, block ->
            val nextBlock = plan.blocks.getOrNull(b + 1)?.firstOrNull()?.exercise
            phases += Phase(PhaseType.FOR_TIME, ForTime.CAP_SEC, block.first().exercise, nextBlock ?: plan.cooldown.firstOrNull(), b, 0,
                group = block.map { it.exercise }, rounds = ForTime.ROUNDS, format = WorkoutFormat.FOR_TIME)
            if (nextBlock != null) {
                phases += Phase(PhaseType.PAUSE, Formats.between(s), next = nextBlock, block = b, position = block.lastIndex, format = WorkoutFormat.FOR_TIME)
            }
        }
    }

    /** AMRAP : chaque bloc de 4 exercices est répété le plus de fois possible pendant amrapMinutes ; pause entre blocs. */
    private fun amrap(plan: WorkoutPlan, phases: MutableList<Phase>) {
        val s = plan.settings
        plan.blocks.forEachIndexed { b, block ->
            val nextBlock = plan.blocks.getOrNull(b + 1)?.firstOrNull()?.exercise
            phases += Phase(PhaseType.AMRAP, s.amrapMinutes * 60, block.first().exercise, nextBlock ?: plan.cooldown.firstOrNull(), b, 0,
                group = block.map { it.exercise }, format = WorkoutFormat.AMRAP)
            if (nextBlock != null) {
                val between = if (s.pauseSec > 0) s.pauseSec else maxOf(s.transitionSec, GET_READY_SEC)
                phases += Phase(PhaseType.PAUSE, between, next = nextBlock, block = b, position = block.lastIndex, format = WorkoutFormat.AMRAP)
            }
        }
    }

    /** Pyramide : 8 efforts de 20 à 50 s puis de 50 à 20 s (2 blocs), transition entre efforts, pause entre pyramides. */
    private fun pyramid(plan: WorkoutPlan, phases: MutableList<Phase>) {
        val s = plan.settings
        val all = plan.blocks.flatMapIndexed { b, block -> block.mapIndexed { p, pe -> Triple(b, p, pe.exercise) } }
        all.forEachIndexed { k, (b, p, e) ->
            val step = k % Formats.PYRAMID_STEPS.size
            val next = all.getOrNull(k + 1)?.third
            phases += Phase(PhaseType.EFFORT, Formats.PYRAMID_STEPS[step], e, next ?: plan.cooldown.firstOrNull(), b, p,
                round = step + 1, rounds = Formats.PYRAMID_STEPS.size, format = WorkoutFormat.PYRAMID)
            if (next == null) return@forEachIndexed
            if (step == Formats.PYRAMID_STEPS.lastIndex && s.pauseSec > 0) {
                phases += Phase(PhaseType.PAUSE, s.pauseSec, next = next, block = b, position = p, format = WorkoutFormat.PYRAMID)
            } else if (s.transitionSec > 0) {
                phases += Phase(PhaseType.TRANSITION, s.transitionSec, next = next, block = b, position = p, format = WorkoutFormat.PYRAMID)
            }
        }
    }

    /** Annonces vocales en anglais d'une phase, par seconde écoulée depuis son début. */
    fun script(phases: List<Phase>, index: Int, phrases: Phrases = Phrases.EN): Map<Int, String> =
        lines(phases, index, phrases).mapValues { (_, l) -> l.joinToString(" ") { it.text } }

    /**
     * Annonces vocales d'une phase, par seconde écoulée depuis son début, dans la langue de [phrases].
     * Les conseils techniques restent en anglais (dits par une voix anglaise).
     */
    fun lines(phases: List<Phase>, index: Int, phrases: Phrases = Phrases.EN): Map<Int, List<Spoken>> {
        val ph = phrases
        val phase = phases[index]
        val prev = phases.getOrNull(index - 1)
        val d = phase.durationSec
        val lines = sortedMapOf<Int, MutableList<Spoken>>()
        fun say(at: Int, text: String, english: Boolean = false) {
            if (at in 0 until maxOf(d, 1)) lines.getOrPut(at) { mutableListOf() } += Spoken(text, english)
        }
        val nextName = phase.next?.name
        val mark = Landmarks.of(phases, index)
        val landmark = when (mark) {
            Landmark.LAST_BLOCK -> ph.lastBlock
            Landmark.LAST_ROUND -> ph.lastRound
            Landmark.LAST_EXERCISE -> ph.lastExercise
            else -> ""
        }

        // Changement de bloc : annonce au début de la première phase du bloc force ou du circuit.
        val sectionStart = prev != null && prev.type != PhaseType.GET_READY && prev.section != phase.section
        val intro = when {
            !sectionStart -> ""
            phase.section == Section.FORCE -> ph.strengthBlock
            phase.section == Section.CIRCUIT -> ph.circuitBlock
            phase.section == Section.COOLDOWN && phase.type == PhaseType.TRANSITION -> ph.coolDown
            else -> ""
        } + if (phase.finisher && (phase.type == PhaseType.TRANSITION || phase.type == PhaseType.PAUSE)) ph.finisher else ""

        when (phase.type) {
            PhaseType.GET_READY -> say(0, ph.getReady + (nextName?.let { " " + ph.next(it) } ?: ""))
            PhaseType.WARMUP, PhaseType.COOLDOWN -> {
                say(0, phase.exercise!!.name)
                cue(phase)?.let { (at, c) -> say(at, c, english = true) }
            }
            PhaseType.TRANSITION -> say(0, (if (prev?.type == PhaseType.EFFORT || prev?.type == PhaseType.AMRAP || prev?.type == PhaseType.FOR_TIME) ph.rest + " " else "") + intro + ph.next(nextName ?: ""))
            PhaseType.REST -> if (phase.format == WorkoutFormat.TABATA) {
                say(0, ph.rest)
            } else if (phase.format == WorkoutFormat.EMOM || phase.format == WorkoutFormat.HIIT) {
                // Récupération courte : « Rest », puis l'exercice suivant 10 s avant la reprise.
                say(0, ph.rest)
                if (d >= 15 && nextName != null) say(d - 10, ph.next(nextName))
            } else {
                say(0, ph.restBack(d))
                if (d >= 20 && nextName != null) say(d - 10, ph.nextRound(nextName, phase.set))
            }
            PhaseType.PAUSE -> {
                say(0, ph.breakBack(d))
                if (d >= 20 && nextName != null) say(d - 10, intro + ph.next(nextName))
            }
            PhaseType.EFFORT -> {
                // Tri-set : le tour est annoncé au premier exercice de chaque tour.
                val set = if (phase.section == Section.FORCE && phase.set > 0 && phase.position % ForceBlock.GROUP_SIZE == 0) ph.round(phase.set) else ""
                val round = when {
                    phase.round == 0 -> ""
                    phase.format == WorkoutFormat.EMOM -> ph.minute(phase.round)
                    phase.format == WorkoutFormat.TABATA -> ph.round(phase.round)
                    // HIIT : le tour est annoncé à son premier exercice.
                    phase.format == WorkoutFormat.HIIT && phase.position == 0 -> ph.round(phase.round)
                    else -> ""
                }
                // Movement Pattern : le tour est annoncé à son premier exercice.
                val patternRound = if (phase.pattern != Pattern.NONE && phase.position == 0 && phase.block >= 0) ph.round(phase.block + 1) else ""
                say(0, "$intro$landmark$set$round$patternRound" + ph.go(phase.exercise!!.name))
                cue(phase)?.let { (at, c) -> say(at, c, english = true) }
            }
            PhaseType.AMRAP -> {
                say(0, intro + landmark + ph.amrap(d / 60))
                if (d >= 120) say(d - 60, ph.oneMinuteLeft)
            }
            // For Time : départ et première étape ; les étapes suivantes sont annoncées à chaque « Fait ».
            PhaseType.FOR_TIME -> {
                say(0, intro + landmark + ph.forTime(phase.rounds, d / 60) + " " + (phase.group.firstOrNull()?.let { ForTime.announce(it, ph) } ?: ""))
                if (d >= 120) say(d - 60, ph.oneMinuteLeft)
            }
        }
        // Sangles : la hauteur à régler, dite dès le début de la phase qui précède l'exercice aux sangles.
        if (phase.straps != StrapHeight.NONE) say(0, ph.straps(phase.straps))
        // Moitié de la séance passée : dit au début de la première phase de la seconde moitié.
        if (mark == Landmark.HALFWAY) say(0, ph.workoutHalfway)
        // Mi-parcours de chaque intervalle (effort, échauffement, transition, pause). Pour un exercice, « Halfway! »
        // se règle exercice par exercice ; un exercice unilatéral a « Switch in 3, 2, 1 » juste avant, pour changer
        // de côté pile à la mi-exercice. Un étirement unilatéral annonce le changement de côté.
        val shortRest = phase.type == PhaseType.REST &&
            (phase.format == WorkoutFormat.TABATA || phase.format == WorkoutFormat.EMOM || phase.format == WorkoutFormat.HIIT)
        if (phase.type == PhaseType.COOLDOWN) {
            if (phase.exercise?.unilateral == true) say(d / 2, ph.switchSides)
        } else if (phase.type != PhaseType.GET_READY && phase.type != PhaseType.AMRAP && phase.type != PhaseType.FOR_TIME && !shortRest && d >= HALFWAY_MIN_SEC) {
            val half = d / 2
            val e = phase.exercise
            if (e?.unilateral == true && half - 3 >= SWITCH_MIN_START) {
                say(half - 3, ph.switchIn3)
                say(half - 2, "2")
                say(half - 1, "1")
            }
            if (e == null || e.halfway) say(half, ph.halfway)
        }
        // Encouragement aux trois quarts du dernier effort de chaque bloc (ou tour), quand la fatigue monte : après
        // « Halfway! » et avant le 3, 2, 1, sans chevaucher le conseil technique (dit avant la mi-exercice).
        if (lastEffortOfBlock(phases, index)) {
            val at = d * 3 / 4
            if (at >= d / 2 + KEEP_IT_UP_GAP_SEC && at + KEEP_IT_UP_SPOKEN_SEC <= d - 3) say(at, ph.keepItUp)
        }
        // Compte à rebours 3, 2, 1 à la fin de chaque phase (sauf les étirements, enchaînés en douceur).
        if (phase.type != PhaseType.COOLDOWN) for (n in 3 downTo 1) if (d - n > 0) say(d - n, "$n")
        // Plusieurs annonces à la même seconde (départ, hauteur des sangles, moitié de la séance) : une seule phrase,
        // dite d'un trait, plutôt que des phrases en file d'attente qui partent avec plusieurs secondes de retard.
        for ((at, list) in lines) lines[at] = merged(list)
        return lines
    }

    /** Dernier effort d'un bloc (ou d'un tour) de la partie principale, hors finisher. */
    internal fun lastEffortOfBlock(phases: List<Phase>, index: Int): Boolean {
        val p = phases[index]
        if (p.type != PhaseType.EFFORT || p.section != Section.CIRCUIT || p.finisher || p.block < 0) return false
        val nextEffort = (index + 1 until phases.size).firstOrNull { phases[it].type == PhaseType.EFFORT && phases[it].section == Section.CIRCUIT }
        return nextEffort == null || phases[nextEffort].block != p.block || phases[nextEffort].finisher
    }

    /** Annonces consécutives de même langue réunies en une phrase (« Rest. Next: Suspensions Row. Straps high. »). */
    private fun merged(list: MutableList<Spoken>): MutableList<Spoken> {
        val out = mutableListOf<Spoken>()
        for (l in list) {
            val last = out.lastOrNull()
            if (last != null && last.english == l.english) out[out.lastIndex] = Spoken(joined(last.text, l.text), l.english)
            else out += l
        }
        return out
    }

    private fun joined(a: String, b: String): String {
        val first = a.trimEnd()
        return if (first.isEmpty() || first.last() in ".!?:。！？：؟") "$first $b" else "$first. $b"
    }

    /**
     * Conseil technique (premier conseil de l'exercice, quelques mots-clés en anglais) et seconde où il est dit :
     * à mi-chemin entre le départ et la mi-exercice, ou l'annonce « Switch in 3 » d'un exercice unilatéral.
     * Rien si l'intervalle est trop court pour le dire sans empiéter sur ces annonces.
     */
    internal fun cue(phase: Phase): Pair<Int, String>? {
        val e = phase.exercise ?: return null
        val text = e.cues.firstOrNull { it.isNotBlank() }?.trim() ?: return null
        val half = phase.durationSec / 2
        val end = if (e.unilateral && half - 3 >= SWITCH_MIN_START) half - 3 else half
        val at = maxOf(CUE_MIN_START, end / 2)
        return if (at + CUE_SPOKEN_SEC <= end) at to text else null
    }

    fun totalSeconds(phases: List<Phase>) = phases.sumOf { it.durationSec }
}

/** Repère de séance annoncé au début d'une phase. */
enum class Landmark { NONE, HALFWAY, LAST_BLOCK, LAST_ROUND, LAST_EXERCISE }

/**
 * Repères dits à la voix pour savoir où on en est sans regarder l'écran : « Halfway through the workout » à la
 * première phase de la partie principale qui commence après la moitié de la séance, « Last block » au premier
 * exercice du dernier bloc (Circuit, EMOM, HIIT, AMRAP, For Time), « Last round » au premier exercice du dernier
 * tour de Movement Pattern, « Last exercise » au dernier exercice de la partie principale (Tabata : à son premier
 * tour). Un seul repère par phase ; les repères de fin passent avant la moitié.
 */
object Landmarks {
    private val BLOCK_FORMATS = setOf(WorkoutFormat.CIRCUIT, WorkoutFormat.EMOM, WorkoutFormat.HIIT, WorkoutFormat.AMRAP, WorkoutFormat.FOR_TIME)
    private val STARTS = setOf(PhaseType.EFFORT, PhaseType.AMRAP, PhaseType.FOR_TIME)

    fun of(phases: List<Phase>, index: Int): Landmark {
        val main = phases.indices.filter { phases[it].section == Section.CIRCUIT && phases[it].type in STARTS && !phases[it].finisher }
        if (main.size < 2) return Landmark.NONE
        val last = lastExercise(phases, main)
        if (index == last) return Landmark.LAST_EXERCISE
        val p = phases[index]
        val lastBlock = main.maxOf { phases[it].block }
        val firstOfLastBlock = main.firstOrNull { phases[it].block == lastBlock }
        if (lastBlock >= 1 && index == firstOfLastBlock && firstOfLastBlock != last) {
            if (p.pattern != Pattern.NONE) return Landmark.LAST_ROUND
            if (p.format in BLOCK_FORMATS) return Landmark.LAST_BLOCK
        }
        if (index == halfway(phases)) return Landmark.HALFWAY
        return Landmark.NONE
    }

    /** Dernier exercice de la partie principale ; en Tabata, son premier tour. */
    private fun lastExercise(phases: List<Phase>, main: List<Int>): Int {
        val i = main.last()
        val p = phases[i]
        if (p.type != PhaseType.EFFORT || p.format != WorkoutFormat.TABATA) return i
        return main.first { phases[it].block == p.block && phases[it].position == p.position }
    }

    /** Première phase de la partie principale (hors préparation et échauffement) qui commence après la moitié. */
    private fun halfway(phases: List<Phase>): Int {
        val total = phases.sumOf { it.durationSec }
        var start = 0
        for ((i, p) in phases.withIndex()) {
            if (start * 2 >= total && (p.section == Section.CIRCUIT || p.section == Section.FORCE) &&
                p.type != PhaseType.GET_READY && p.type != PhaseType.WARMUP) return i
            start += p.durationSec
        }
        return -1
    }
}
