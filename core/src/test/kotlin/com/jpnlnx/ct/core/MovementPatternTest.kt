package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.sql.DriverManager
import kotlin.random.Random

class MovementPatternTest {

    private val boardText = File("../app/src/main/assets/exercise_board.json").readText()
    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(boardText)

    private fun of(name: String) = PatternRules.of(name)

    // ── Attribution automatique ──────────────────────────────────────────

    @Test
    fun `exemples du cahier des charges`() {
        assertEquals(Patterns(Pattern.PULL_H), of("TRX Row"))
        assertEquals(Patterns(Pattern.HINGE), of("Kettlebell Swing"))
        assertEquals(Patterns(Pattern.SQUAT, Pattern.PULL_H), of("TRX Squat to Row"))
        assertEquals(Patterns(Pattern.ROTATION), of("Band Standing Pallof Press"))
    }

    @Test
    fun `ordre des regles - la premiere qui correspond l'emporte`() {
        assertEquals(Pattern.CARRY, of("Kettlebell Suitcase Carry").pattern)
        assertEquals(Pattern.CARRY, of("Farmer Walk").pattern)
        assertEquals(Pattern.PULL_V, of("Bar Pull-ups").pattern)
        assertEquals(Pattern.PULL_V, of("Bar Chin-ups").pattern)
        assertEquals(Pattern.PULL_V, of("Band Straight-Arm Pulldown").pattern)
        assertEquals(Pattern.PULL_V, of("Bar Lock-off Hold").pattern)
        // Suspensions bras tendus (31 décembre 2026) : HANG, relevés de jambes suspendus compris ; pas les tractions.
        assertEquals(Pattern.HANG, of("Bar Offset Hang").pattern)
        assertEquals(Pattern.HANG, of("Bar Hold").pattern)
        assertEquals(Pattern.HANG, of("Bar Jump to Hang").pattern)
        assertEquals(Pattern.HANG, PatternRules.single("Bar Hanging Knee Raise"))
        assertEquals(Pattern.HANG, PatternRules.single("Bar Hanging Leg Raise"))
        assertEquals(Pattern.HANG, of("Bar Hanging Windshield Wipers").pattern)
        assertEquals(Pattern.HANG, of("Bar Hanging Hollow Hold").pattern)
        assertEquals(Pattern.HANG, of("Bar Scapular Pull-ups").pattern)
        assertEquals(Pattern.HANG, of("Bar Towel Hang").pattern)
        assertEquals(Pattern.HANG, of("Bar Hanging L-Sit Hold").pattern)
        assertEquals(Pattern.PULL_V, of("Bar Scapular Pull-up to Knee Tuck").pattern)
        assertEquals(Pattern.PULL_V, of("Bar Pull-Ups to Knee Raise").pattern)
        assertEquals(Pattern.HINGE, of("Kettlebell Hang Clean").pattern)
        // Le Toes-to-Ceiling reste en CORE.
        assertEquals(Patterns(Pattern.ROTATION), of("Bar Band Assisted Toes-to-Ceiling"))
        assertEquals(Pattern.PULL_H, of("Dumbbell Renegade Row").pattern) // row avant renegade
        assertEquals(Pattern.PULL_H, of("Dumbbell Rear Delt Fly").pattern)
        assertEquals(Pattern.PULL_H, of("Kettlebell High Pull").pattern)
        assertEquals(Pattern.PUSH_V, of("Kettlebell Clean and Press").pattern) // avant clean (HINGE)
        assertEquals(Pattern.PUSH_V, of("Kettlebell Thruster").pattern) // avant squat
        assertEquals(Pattern.PUSH_V, of("Wall Walk").pattern)
        assertEquals(Pattern.PUSH_H, of("Diamond Push-Ups").pattern)
        assertEquals(Pattern.PUSH_H, of("Triceps Dips").pattern)
        assertEquals(Pattern.PUSH_H, of("Planche Lean").pattern)
        assertEquals(Pattern.HINGE, of("Kettlebell Squat Clean").pattern) // clean avant squat
        assertEquals(Pattern.HINGE, of("Suspensions Hamstring Curl").pattern)
        assertEquals(Pattern.LUNGE, of("Dumbbell Bulgarian Split Squat").pattern) // avant squat
        assertEquals(Pattern.LUNGE, of("Cossack Squats").pattern)
        assertEquals(Pattern.SQUAT, of("Kettlebell Goblet Squat").pattern)
        assertEquals(Pattern.ROTATION, of("Side Plank").pattern)
        assertEquals(Pattern.ROTATION, of("Side Plank with Hip Dips").pattern) // « hip dips » n'est pas une poussée
        assertEquals(Pattern.ROTATION, of("Kettlebell Turkish Get-up").pattern)
        assertEquals(Pattern.ROTATION, PatternRules.single("Suspensions Mountain Climber")) // puis sans schéma (nettoyage)
        // Isolation de la bibliothèque : schéma forcé le plus proche.
        assertEquals(Pattern.PULL_H, of("Dumbbell Bicep Curl").pattern)
        assertEquals(Pattern.PUSH_V, of("Dumbbell Lateral Raise").pattern)
        // Nettoyage de la bibliothèque : isolation et déplacements sans schéma.
        assertEquals(Patterns(Pattern.NONE), of("Suspensions Triceps Extensions"))
        assertEquals(Patterns(Pattern.CARRY), of("Bear Walk"))
        assertEquals("MOTION", Pattern.CARRY.displayName)
        assertEquals(Patterns(Pattern.SQUAT, Pattern.PUSH_H), of("Suspensions Slow Burpee"))
        // Nom inconnu sans règle : sans schéma.
        assertEquals(Pattern.NONE, of("Dumbbell Wrist Curl").pattern)
        // Insensible à la casse.
        assertEquals(Pattern.HINGE, of("KETTLEBELL SWING").pattern)
    }

    @Test
    fun `nom combine - partie avant to pour pattern, apres pour pattern2`() {
        assertEquals(Patterns(Pattern.SQUAT, Pattern.PUSH_V), of("Dumbbell Squat to Press"))
        assertEquals(Patterns(Pattern.HINGE, Pattern.PULL_H), of("Dumbbell Romanian Deadlift to Row"))
        assertEquals(Patterns(Pattern.LUNGE, Pattern.PULL_H), of("Suspensions Reverse Lunge to Row"))
        assertEquals(Patterns(Pattern.SQUAT, Pattern.PULL_V), of("Band Squat to Pulldown"))
        assertEquals(Patterns(Pattern.PULL_V, Pattern.PUSH_H), of("Bar Pull-up to Push-up"))
        // Partie avant « to » sans schéma : le nom entier est classé.
        assertEquals(Patterns(Pattern.PUSH_H), of("DownDog To Push-Ups"))
        // Même schéma des deux côtés : pas de secondaire.
        assertEquals(Patterns(Pattern.LUNGE), of("Reverse Lunges to Airplane"))
    }

    @Test
    fun `echauffements et etirements restent en NONE`() {
        assertEquals(Patterns(Pattern.NONE), PatternRules.of("Bodyweight Squat", Category.WARMUP))
        assertEquals(Patterns(Pattern.NONE), PatternRules.of("Hip Hinge Stretch", Category.COOLDOWN))
        assertTrue(board.filter { it.category.isRoutine }.all { it.pattern == Pattern.NONE && it.pattern2 == Pattern.NONE })
    }

    @Test
    fun `la base integree porte les schemas des regles et couvre les 10 schemas`() {
        board.filter { !it.category.isRoutine }.forEach { e ->
            assertEquals(e.name, PatternRules.of(e.name, e.category), Patterns(e.pattern, e.pattern2))
        }
        Pattern.ROUND.forEach { p -> assertTrue(p.name, board.any { it.pattern == p }) }
        assertTrue(board.filter { it.pattern == Pattern.CARRY }.all { it.category == Category.WEIGHTS || it.category == Category.BODYWEIGHT })
        val report = PatternRules.report(board)
        assertTrue(report.contains("CARRY : 26"))
        assertTrue(report.contains("HANG : 18"))
        assertTrue(board.filter { it.pattern == Pattern.HANG }.all { it.category == Category.BAR })
        // Hors échauffements et étirements, seuls les exercices remis sans schéma par le nettoyage n'en ont pas,
        // plus 3 ajouts du 25 décembre 2026 que JPN a voulus sans schéma.
        val noneAdded = listOf("Slow Mountain Climber", "Squat One Leg Kick", "Lateral Single-Leg Hop")
        val none = board.filter { !it.category.isRoutine && it.pattern == Pattern.NONE }
        assertTrue(none.isNotEmpty())
        none.forEach { assertTrue(it.name, LibraryCleanup.key(it.name) in (LibraryCleanup.NO_PATTERN + noneAdded).map(LibraryCleanup::key)) }
        assertFalse(report.contains("Arm Circles"))
    }

    // ── Migration de la base ─────────────────────────────────────────────

    @Test
    fun `migration 6 vers 7 - schemas attribues, historique, favoris et lastDone gardes`() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { c ->
            c.createStatement().use { st ->
                st.execute(
                    "CREATE TABLE exercises (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, category TEXT NOT NULL, " +
                        "zone INTEGER NOT NULL, level INTEGER NOT NULL, cues TEXT NOT NULL, unilateral INTEGER NOT NULL, " +
                        "halfway INTEGER NOT NULL DEFAULT 1, lastDone INTEGER, favorite INTEGER NOT NULL DEFAULT 0, " +
                        "block TEXT NOT NULL DEFAULT 'circuit', tooHard INTEGER NOT NULL DEFAULT 0)"
                )
                st.execute(
                    "CREATE TABLE sessions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, startedAt INTEGER NOT NULL, endedAt INTEGER NOT NULL, " +
                        "activeSec INTEGER NOT NULL, completed INTEGER NOT NULL, planJson TEXT NOT NULL, doneJson TEXT NOT NULL, rpe INTEGER, rounds TEXT)"
                )
                st.execute("INSERT INTO exercises VALUES (1, 'Suspensions Squat to Row', 'sangles', 4, 2, '', 0, 1, 1700000000000, 1, 'circuit', 0)")
                st.execute("INSERT INTO exercises VALUES (2, 'Kettlebell Swing', 'poids', 4, 2, '', 0, 1, NULL, 0, 'force', 1)")
                st.execute("INSERT INTO exercises VALUES (3, 'Arm Circles', 'echauffement', 1, 1, '', 0, 1, NULL, 0, 'circuit', 0)")
                st.execute("INSERT INTO exercises VALUES (4, 'Dumbbell Wrist Curl', 'poids', 1, 1, '', 0, 1, NULL, 0, 'circuit', 0)")
                st.execute("INSERT INTO sessions VALUES (1, 10, 20, 600, 1, '{}', '[]', 7, NULL)")

                Migrations.SQL_6_7.forEach(st::execute)
                val rows = mutableListOf<Migrations.Row>()
                st.executeQuery("SELECT id, name, category FROM exercises").use { r ->
                    while (r.next()) rows += Migrations.Row(r.getLong(1), r.getString(2), r.getString(3))
                }
                Migrations.patternUpdates(rows).forEach { (sql, args) ->
                    c.prepareStatement(sql).use { ps ->
                        args.forEachIndexed { i, a -> ps.setObject(i + 1, a) }
                        ps.executeUpdate()
                    }
                }
                val got = mutableMapOf<Long, Pair<String, String>>()
                st.executeQuery("SELECT id, pattern, pattern2 FROM exercises").use { r ->
                    while (r.next()) got[r.getLong(1)] = r.getString(2) to r.getString(3)
                }
                assertEquals("squat" to "pull_h", got[1])
                assertEquals("hinge" to "none", got[2])
                assertEquals("none" to "none", got[3])
                assertEquals("none" to "none", got[4])
                st.executeQuery("SELECT lastDone, favorite, block, tooHard FROM exercises WHERE id = 1").use { r ->
                    assertTrue(r.next()); assertEquals(1700000000000L, r.getLong(1)); assertEquals(1, r.getInt(2)); assertEquals("circuit", r.getString(3))
                }
                st.executeQuery("SELECT block, tooHard FROM exercises WHERE id = 2").use { r ->
                    assertTrue(r.next()); assertEquals("force", r.getString(1)); assertEquals(1, r.getInt(2))
                }
                st.executeQuery("SELECT COUNT(*), MAX(rpe) FROM sessions").use { r -> r.next(); assertEquals(1, r.getInt(1)); assertEquals(7, r.getInt(2)) }
                // Bilan : compte par schéma et liste des NONE hors échauffements.
                val report = Migrations.patternReport(rows)
                assertTrue(report.contains("SQUAT : 1"))
                assertTrue(report.contains("Dumbbell Wrist Curl"))
                assertFalse(report.contains("Arm Circles"))
            }
        }
    }

    // ── Import ───────────────────────────────────────────────────────────

    @Test
    fun `import ancien format - schemas absents attribues par les regles`() {
        val old = """[{"id": 1, "name": "Suspensions Squat to Row", "cat": "sangles", "col": 4, "diff": 2},
            {"id": 2, "name": "Arm Circles", "cat": "echauffement", "col": 1, "diff": 1}]"""
        val list = ExerciseImporter.parseBoardJson(old)
        assertEquals(Pattern.SQUAT, list[0].pattern)
        assertEquals(Pattern.PULL_H, list[0].pattern2)
        assertEquals(Pattern.NONE, list[1].pattern)
        // Fichier texte : règles aussi.
        val txt = ExerciseImporter.parseTxt("Kettlebell Swing;Poids;4;2").exercises.single()
        assertEquals(Pattern.HINGE, txt.pattern)
    }

    @Test
    fun `import nouveau format - schemas lus tels quels, modifications manuelles gardees`() {
        val json = """[{"id": 1, "name": "Kettlebell Swing", "cat": "poids", "col": 4, "diff": 2, "pattern": "squat", "pattern2": "carry"},
            {"id": 2, "name": "Arm Circles", "cat": "echauffement", "col": 1, "diff": 1, "pattern": "rotation", "pattern2": "none"}]"""
        val list = ExerciseImporter.parseBoardJson(json)
        assertEquals(Pattern.SQUAT, list[0].pattern)
        assertEquals(Pattern.CARRY, list[0].pattern2)
        assertEquals(Pattern.ROTATION, list[1].pattern)
    }

    @Test
    fun `plan et exercices faits - schemas en minuscules, anciens plans relus`() {
        val e = board.first { it.name == "Kettlebell Swing" }
        val text = SessionJson.json.encodeToString(Exercise.serializer(), e)
        assertTrue(text.contains("\"pattern\":\"hinge\""))
        assertTrue(text.contains("\"pattern2\":\"none\""))
        // Exercice enregistré avant les schémas : NONE.
        val old = SessionJson.json.decodeFromString(Exercise.serializer(),
            """{"id":1,"name":"Kettlebell Swing","category":"WEIGHTS","zone":"FULL","level":2}""")
        assertEquals(Pattern.NONE, old.pattern)
        // doneJson : tour, place et schéma de la place.
        val done = SessionJson.encodeDone(listOf(DoneExercise(e, Section.CIRCUIT, round = 2, position = 4, pattern = Pattern.HINGE)))
        val back = SessionJson.decodeDoneSections(done).single()
        assertEquals(2, back.round)
        assertEquals(4, back.position)
        assertEquals(Pattern.HINGE, back.pattern)
        assertEquals(Pattern.NONE, SessionJson.decodeDoneSections(SessionJson.encodeDone(listOf(DoneExercise(e, Section.CIRCUIT)))).single().pattern)
    }

    // ── Réglage Movement Pattern ─────────────────────────────────────────

    private val custom = SessionSettings(
        split = mapOf(Equipment.WEIGHTS to 70, Equipment.STRAPS to 30), zones = setOf(Zone.UPPER),
        forceEnabled = true, circuitMode = CircuitMode.ALTERNATE, exerciseChoice = ExerciseChoice.FAVORITES,
        effortSec = 40, transitionSec = 20, format = WorkoutFormat.EMOM, totalMinutes = 45, pauseSec = 60,
    )

    @Test
    fun `cocher impose et verrouille, decocher restaure`() {
        val on = custom.withMovementPattern(true)
        assertTrue(on.movementPattern)
        assertEquals(Equipment.entries.associateWith { 20 }, on.split)
        assertEquals(Zone.entries.toSet(), on.zones)
        assertFalse(on.forceEnabled)
        assertEquals(CircuitMode.PYRAMID, on.circuitMode)
        assertEquals(ExerciseChoice.RANDOM, on.exerciseChoice)
        assertEquals(50, on.effortSec)
        assertEquals(15, on.transitionSec)
        assertEquals(WorkoutFormat.CIRCUIT, on.format)
        assertEquals(45, on.totalMinutes)
        // Verrou : une modification d'un réglage imposé est annulée.
        assertEquals(Zone.entries.toSet(), on.copy(zones = setOf(Zone.CORE)).withMovementPatternLocks().zones)
        assertEquals(50, on.copy(effortSec = 30).withMovementPatternLocks().effortSec)
        // Réglages non imposés : modifiables.
        assertEquals(30, on.copy(totalMinutes = 30).withMovementPatternLocks().totalMinutes)
        val off = on.copy(totalMinutes = 30).withMovementPattern(false)
        assertEquals(custom.copy(totalMinutes = 30), off)
        // Sauvegarde : l'option et les réglages à restaurer sont relus.
        val text = SessionJson.json.encodeToString(SessionSettings.serializer(), on)
        val back = SessionJson.json.decodeFromString(SessionSettings.serializer(), text)
        assertEquals(on, back)
        assertEquals(custom, back.withMovementPattern(false))
        // Réglages d'avant l'option : décochée.
        assertFalse(SessionJson.json.decodeFromString(SessionSettings.serializer(), """{"totalMinutes":45}""").movementPattern)
    }

    @Test
    fun `sans poids du corps - sa part revient aux autres materiels`() {
        val on = custom.withMovementPattern(true).copy(movementBodyweight = false).withMovementPatternLocks()
        assertEquals(Equipment.entries - Equipment.BODYWEIGHT, on.selected)
        assertEquals(100, on.split.values.sum())
        // Recocher Poids du corps : les 5 matériels reviennent à parts égales.
        assertEquals(Equipment.entries.associateWith { 20 }, on.copy(movementBodyweight = true).withMovementPatternLocks().split)
        // Décocher Movement Pattern : le matériel d'avant revient tel quel.
        assertEquals(custom.split, on.withMovementPattern(false).split)
        // Tirage : les places vont aux 4 autres matériels, Poids du corps ne sort qu'en dernier recours.
        for (seed in 1..20) {
            val plan = SessionGenerator(Random(seed)).generate(board, on.copy(totalMinutes = 60))
            val circuit = plan.blockExercises
            assertTrue(circuit.isNotEmpty())
            assertTrue(circuit.all { it.equipment != Equipment.BODYWEIGHT || it.complement })
            val counts = circuit.filter { !it.complement }.groupingBy { it.equipment }.eachCount()
            assertEquals((Equipment.entries - Equipment.BODYWEIGHT).toSet(), counts.keys)
        }
    }

    // ── Structure en tours de 10 (9 sans la barre) ──────────────────────

    private fun mp(minutes: Int, warmup: Boolean = true, cooldown: CooldownMode = CooldownMode.OFF) =
        SessionSettings(totalMinutes = minutes, warmup = warmup, cooldown = cooldown).withMovementPattern(true)

    @Test
    fun `nombre de tours - duree moins echauffement, divisee par 10 x (effort + transition)`() {
        // 60 min − 5 min d'échauffement = 3300 s ; un tour = 10 × 65 = 650 s → 5 tours (3250 s), reste 50 s → aucun.
        assertEquals(MovementPattern.Layout(5, 0, 10), MovementPattern.layout(mp(60)))
        // 45 min : 2400 s → 3 tours (1950 s), reste 450 s → 6 exercices.
        assertEquals(MovementPattern.Layout(3, 6, 10), MovementPattern.layout(mp(45)))
        // Retour au calme (4 min) : déduit avant le calcul. 3060 s → 4 tours, reste 460 s → 7 exercices.
        assertEquals(MovementPattern.Layout(4, 7, 10), MovementPattern.layout(mp(60, cooldown = CooldownMode.OFFER)))
        // Sans échauffement : 30 min = 1800 s → 2 tours, reste 500 s → 7.
        assertEquals(MovementPattern.Layout(2, 7, 10), MovementPattern.layout(mp(30, warmup = false)))
        // Séance trop courte : au moins un exercice.
        assertEquals(MovementPattern.Layout(0, 1, 10), MovementPattern.layout(mp(5)))
        // Sans la barre : tours de 9 (585 s), 3300 s → 5 tours, reste 375 s → 5 exercices.
        assertEquals(MovementPattern.Layout(5, 5, 9), MovementPattern.layout(noBar(mp(60))))
    }

    /** Réglages sans la barre (hors verrous du format, pour vérifier le tour de 9). */
    private fun noBar(s: SessionSettings) = s.copy(split = Split.equal(Equipment.entries - Equipment.PULLUP_BAR))

    @Test
    fun `sans la barre - pas de place HANG, tours de 9 sans trou`() {
        assertEquals(Pattern.ROUND - Pattern.HANG, Pattern.round(listOf(Equipment.BODYWEIGHT, Equipment.WEIGHTS)))
        assertEquals(Pattern.ROUND, Pattern.round(Equipment.entries))
        val s = noBar(mp(60))
        val rounds = MovementPatternGenerator(Random(1)).rounds(board, s, Rotation(), 0)
        assertEquals(listOf(9, 9, 9, 9, 9, 5), rounds.map { it.size })
        rounds.flatten().forEach { pe ->
            assertTrue(pe.pattern != Pattern.HANG)
            assertTrue(pe.exercise.name, pe.exercise.category != Category.BAR)
        }
    }

    @Test
    fun `poigne - pas de suspension juste avant ou apres une traction`() {
        repeat(30) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(board, mp(60))
            val all = plan.blocks.flatten()
            all.zipWithNext().forEach { (a, b) ->
                val pair = setOf(a.exercise.pattern, b.exercise.pattern)
                assertFalse("${a.exercise.name} / ${b.exercise.name}", pair == setOf(Pattern.HANG, Pattern.PULL_V))
            }
        }
    }

    @Test
    fun `seance - tours de 10 dans l'ordre fixe, schema de chaque place respecte`() {
        repeat(20) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(board, mp(60))
            assertEquals(5, plan.blocks.size)
            assertEquals(listOf(10, 10, 10, 10, 10), plan.blocks.map { it.size })
            assertTrue(plan.force.isEmpty())
            assertEquals(10, plan.warmup.size)
            plan.blocks.forEachIndexed { r, round ->
                round.forEachIndexed { k, pe ->
                    assertEquals(Pattern.ROUND[k], pe.pattern)
                    assertEquals(r + 1, pe.round)
                    assertEquals(k + 1, pe.position)
                    assertTrue("${pe.exercise.name} ≠ ${pe.pattern}", pe.exercise.hasPattern(pe.pattern))
                    assertFalse(pe.exercise.category.isRoutine)
                }
            }
            // Pas de répétition tant qu'il reste d'autres candidats du schéma.
            for (p in Pattern.ROUND) {
                val picked = plan.blockExercises.filter { it.pattern == p }.map { it.exercise.key }
                val candidates = board.filter { !it.category.isRoutine && it.hasPattern(p) }.map { it.key }.toSet()
                if (picked.size <= candidates.size) assertEquals(p.name, picked.size, picked.toSet().size)
            }
        }
    }

    @Test
    fun `timeline - effort et transition enchaines, duree d'un tour = 10 x (effort + transition)`() {
        val plan = SessionGenerator(Random(3)).generate(board, mp(45))
        val phases = Timeline.build(plan)
        assertEquals(0, phases.count { it.type == PhaseType.PAUSE })
        val efforts = phases.filter { it.type == PhaseType.EFFORT }
        assertEquals(36, efforts.size)
        assertTrue(efforts.all { it.durationSec == 50 && it.pattern != Pattern.NONE })
        assertEquals(Pattern.HINGE, efforts[3].pattern)
        assertEquals(1, efforts[12].block)
        assertEquals(2, efforts[12].position)
        // Tours : 3 × 650 s et 6 exercices de 65 s, moins la dernière transition.
        assertEquals(3 * 650 + 6 * 65 - 15, Timeline.totalSeconds(phases.filter { it.pattern != Pattern.NONE }))
        // Annonce du tour au premier exercice de chaque tour.
        val first = phases.indexOfFirst { it.type == PhaseType.EFFORT && it.block == 1 && it.position == 0 }
        assertTrue(Timeline.script(phases, first)[0]!!.startsWith("Round 2."))
        // Une transition porte le tour et le schéma de l'exercice qui suit.
        val t = phases[first - 1]
        assertEquals(PhaseType.TRANSITION, t.type)
        assertEquals(1, t.block)
        assertEquals(Pattern.SQUAT, t.pattern)
        // Unilatéral : « Switch in 3 » gardé à mi-temps.
        val uni = plan.copy(blocks = plan.blocks.map { r -> r.map { it.copy(exercise = it.exercise.copy(unilateral = true, halfway = false, cues = emptyList())) } })
        val up = Timeline.build(uni)
        val i = up.indexOfFirst { it.type == PhaseType.EFFORT }
        assertEquals("Switch in 3", Timeline.script(up, i)[22])
    }

    // ── Pyramide par tour ────────────────────────────────────────────────

    @Test
    fun `pyramide par tour`() {
        assertEquals(listOf(1..2, 3..4, 2..2), MovementPattern.roundLevels(3))
        assertEquals(listOf(1..2, 3..3, 4..4, 2..2), MovementPattern.roundLevels(4))
        assertEquals(listOf(1..1, 2..2, 3..3, 4..4, 2..2), MovementPattern.roundLevels(5))
        assertEquals(listOf(1..1, 2..2, 3..3, 3..3, 4..4, 2..2), MovementPattern.roundLevels(6))
        assertEquals(listOf(1..2), MovementPattern.roundLevels(1))
        (5..12).forEach { n ->
            val l = MovementPattern.roundLevels(n)
            assertEquals(n, l.size)
            assertEquals(1..1, l.first())
            assertEquals(4..4, l[n - 2])
            assertEquals(2..2, l.last())
        }
    }

    @Test
    fun `chaque tour est tire a son niveau, ou au plus proche`() {
        repeat(10) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(board, mp(45))
            val levels = MovementPattern.roundLevels(plan.blocks.size)
            assertEquals(4, plan.blocks.size)
            val pool = board.filter { !it.category.isRoutine }
            // Comme le tirage : schéma principal, le secondaire seulement si le matériel n'a aucun principal de ce schéma.
            fun fits(e: Exercise, p: Pattern) = e.pattern == p || (e.pattern2 == p && pool.none { o -> o.category == e.category && o.pattern == p })
            plan.blocks.forEachIndexed { r, round ->
                round.forEach { pe ->
                    assertEquals(levels[r], pe.targetLevels)
                    // Au niveau du tour, sauf si aucun candidat de ce schéma n'existe à ce niveau.
                    val exists = pool.any { fits(it, pe.pattern) && it.level in levels[r] && !(r == 3 && MovementPattern.excludedFromLastRound(it)) }
                    if (exists && MovementPattern.distance(pe.exercise.level, levels[r]) > 0) {
                        // Seuls cas admis : les candidats à ce niveau sont déjà pris dans la séance, ou écartés par les
                        // limites du secondaire (secondaire du tour déjà pris, même schéma principal qu'une place voisine).
                        val k = round.indexOf(pe)
                        val neighbours = listOfNotNull(round.getOrNull(k - 1), round.getOrNull(k + 1)).map { it.exercise.pattern }
                        val free = pool.filter {
                            it.pattern == pe.pattern && it.pattern !in neighbours && it.level in levels[r] &&
                                it.key !in plan.blockExercises.map { x -> x.exercise.key }
                        }
                        assertTrue("${pe.exercise.name} (tour ${r + 1})", free.isEmpty())
                    }
                }
            }
        }
    }

    @Test
    fun `secondaire limite - un par tour, jamais deux schemas principaux identiques d'affilee`() {
        repeat(30) { seed ->
            for (minutes in listOf(45, 60, 75)) {
                val plan = SessionGenerator(Random(seed)).generate(board, mp(minutes))
                plan.blocks.forEachIndexed { r, round ->
                    val secondary = round.filter { it.exercise.pattern != it.pattern }
                    assertTrue("tour ${r + 1} : ${secondary.map { it.exercise.name }}", secondary.size <= 1)
                }
                plan.blockExercises.zipWithNext().forEach { (a, b) ->
                    assertTrue("${a.exercise.name} puis ${b.exercise.name}", a.exercise.pattern != b.exercise.pattern)
                }
            }
        }
    }

    @Test
    fun `dernier tour - ni niveau 4 ni explosif`() {
        repeat(30) { seed ->
            for (minutes in listOf(30, 45, 60, 75)) {
                val plan = SessionGenerator(Random(seed)).generate(board, mp(minutes))
                plan.blocks.last().forEach { pe ->
                    assertTrue(pe.exercise.name, pe.exercise.level < 4)
                    assertFalse(pe.exercise.name, PatternRules.isExplosive(pe.exercise.name))
                }
            }
        }
        assertTrue(PatternRules.isExplosive("Kettlebell Swing"))
        assertTrue(PatternRules.isExplosive("Band Assisted Jump Squat"))
        assertTrue(PatternRules.isExplosive("Kettlebell Squat Clean"))
        assertFalse(PatternRules.isExplosive("Kettlebell Goblet Squat"))
    }

    @Test
    fun `materiels a parts egales dans la limite des exercices disponibles`() {
        var spread = 0
        repeat(20) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(board, mp(60))
            val counts = plan.blockExercises.groupingBy { it.equipment }.eachCount()
            // Les 5 matériels sont utilisés ; CARRY : poids, ou marches à quatre pattes au poids du corps.
            assertEquals(Equipment.entries.toSet(), counts.keys)
            assertTrue(plan.blockExercises.filter { it.pattern == Pattern.CARRY }.all { it.equipment == Equipment.WEIGHTS || it.equipment == Equipment.BODYWEIGHT })
            spread = maxOf(spread, counts.values.max() - counts.values.min())
        }
        // 50 exercices sur 5 matériels : 10 chacun visés ; l'écart reste limité malgré CARRY et PULL_V contraints.
        assertTrue("écart $spread", spread <= 6)
    }

    @Test
    fun `tirage - les moins recents d'abord`() {
        // Pour chaque matériel, un SQUAT de niveau 1-2 fait il y a longtemps, tous les autres exercices récemment.
        val oldest = Equipment.entries.mapNotNull { eq -> board.firstOrNull { eq.accepts(it) && it.pattern == Pattern.SQUAT && it.level in 1..2 } }
        assertTrue(oldest.size >= 3)
        val rotation = Rotation(emptySet(), board.associate { it.id to 1_000_000L } + oldest.associate { it.id to 10L })
        repeat(20) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(board, mp(45), rotation)
            val pe = plan.blocks[0][0]
            // Le plus ancien de son matériel, sauf s'il a déjà été pris par une autre place SQUAT de niveau 1-2 (dernier tour).
            val o = oldest.first { pe.equipment.accepts(it) }
            assertTrue(pe.exercise.name, pe.exercise == o || plan.blockExercises.any { it.exercise == o })
        }
    }

    @Test
    fun `changer - meme schema, absent de la seance`() {
        val plan = SessionGenerator(Random(1)).generate(board, mp(45))
        val swapped = SessionGenerator(Random(2)).swap(plan, 1, 3, board)
        assertNotNull(swapped)
        val pe = swapped!!.blocks[1][3]
        assertEquals(Pattern.HINGE, pe.pattern)
        assertTrue(pe.exercise.hasPattern(Pattern.HINGE))
        assertTrue(pe.exercise.key !in plan.blockExercises.map { it.exercise.key })
    }

    @Test
    fun `les autres formats ne changent pas`() {
        val s = SessionSettings(split = mapOf(Equipment.BODYWEIGHT to 100), totalMinutes = 45, forceEnabled = false)
        val a = SessionGenerator(Random(5)).generate(board, s)
        val b = SessionGenerator(Random(5)).generate(board, s.withMovementPattern(true).withMovementPattern(false))
        assertEquals(a, b)
        assertTrue(a.blocks.all { it.size == 4 })
        assertTrue(a.blockExercises.all { it.pattern == Pattern.NONE && it.round == 0 })
    }

    // ── Ajouts du 27 décembre 2026 ──────────────────────────────────────

    @Test
    fun `27 decembre - CORE a la barre, trous de niveaux combles, etirements aux sangles en echauffement`() {
        val barCore = board.filter { it.category == Category.BAR && it.pattern == Pattern.ROTATION }.map { it.name }.toSet()
        // 31 décembre 2026 : les quatre suspensions passent en HANG ; seul le Toes-to-Ceiling reste en CORE à la barre.
        assertEquals(setOf("Bar Band Assisted Toes-to-Ceiling"), barCore)
        // Poussée verticale de niveau 1 et tirage horizontal de niveau 4, absents jusque-là.
        assertTrue(board.any { it.pattern == Pattern.PUSH_V && it.level == 1 })
        assertTrue(board.any { it.pattern == Pattern.PULL_H && it.level == 4 })
        assertTrue(board.any { it.category == Category.BAR && it.pattern == Pattern.PULL_H })
        assertEquals(3, board.count { it.category == Category.BAND && it.pattern == Pattern.HINGE })
        // 13 étirements aux sangles : échauffement seulement (ni retour au calme, ni circuit, ni format Mobilité).
        val stretches = board.filter { it.id in 855L..867L }
        assertEquals(13, stretches.size)
        stretches.forEach { e ->
            assertTrue(e.name, e.name.startsWith("Suspensions ") && e.name.endsWith(" Stretch"))
            assertEquals(e.name, Category.WARMUP, e.category)
            assertFalse(e.name, e.mob)
            assertEquals(e.name, Pattern.NONE, e.pattern)
            assertTrue(e.name, e.availableWith(listOf(Equipment.STRAPS)))
            assertFalse(e.name, e.availableWith(listOf(Equipment.BODYWEIGHT, Equipment.WEIGHTS)))
        }
        // Sans les sangles, l'échauffement n'en propose aucun.
        for (seed in 0 until 20) {
            val s = SessionSettings(split = mapOf(Equipment.BODYWEIGHT to 50, Equipment.WEIGHTS to 50))
            val warm = SessionGenerator(Random(seed)).generate(board, s).warmup
            assertTrue(warm.none { it.id in 855L..867L })
        }
    }
}
