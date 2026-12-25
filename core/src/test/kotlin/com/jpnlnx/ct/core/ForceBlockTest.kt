package com.jpnlnx.ct.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.sql.DriverManager
import kotlin.random.Random

class ForceBlockTest {

    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(
        File("../app/src/main/assets/exercise_board.json").readText()
    )

    private fun settings(vararg split: Pair<Equipment, Int>, minutes: Int = 60) =
        SessionSettings(split = split.toMap(), totalMinutes = minutes)

    // ── Bibliothèque ────────────────────────────────────────────────────────

    @Test
    fun `bibliotheque - exercices Force sur chaque materiel, aucun echauffement`() {
        val force = board.filter { it.block == Block.FORCE }
        assertEquals(44, force.size)
        assertTrue(force.none { it.category == Category.WARMUP })
        // Uniquement des exercices difficiles (niveau 3-4).
        assertTrue(force.all { it.level >= 3 })
        for (cat in listOf(Category.BODYWEIGHT, Category.BAR, Category.WEIGHTS, Category.STRAPS, Category.BAND)) {
            assertTrue(cat.label, force.any { it.category == cat })
        }
        // Chaque matériel avec des exercices de jambes a de quoi faire tirage, poussée et jambes (sauf la barre : tirage).
        for (cat in listOf(Category.WEIGHTS, Category.STRAPS)) {
            val m = force.filter { it.category == cat }.map { Movement.of(it) }.toSet()
            assertTrue("${cat.label} $m", m.containsAll(listOf(Movement.PULL, Movement.PUSH, Movement.LEGS)))
        }
        assertTrue(force.filter { it.isBar }.all { Movement.of(it) == Movement.PULL })
    }

    @Test
    fun `mouvement deduit de la zone et du nom`() {
        fun ex(name: String, zone: Zone) = Exercise(0, name, Category.WEIGHTS, zone, 3)
        assertEquals(Movement.PULL, Movement.of(ex("Dumbbell Bent-Over Row", Zone.UPPER)))
        assertEquals(Movement.PULL, Movement.of(ex("Bar Chin-ups", Zone.UPPER)))
        assertEquals(Movement.PUSH, Movement.of(ex("Kettlebell Floor Press", Zone.UPPER)))
        assertEquals(Movement.PUSH, Movement.of(ex("Diamond Push-Ups", Zone.UPPER)))
        assertEquals(Movement.LEGS, Movement.of(ex("Kettlebell Goblet Squat", Zone.LOWER)))
        assertEquals(Movement.LEGS, Movement.of(ex("Band Assisted Pistol Squat", Zone.FULL)))
        assertEquals(Movement.OTHER, Movement.of(ex("Dumbbell Bicep Curl", Zone.UPPER)))
    }

    // ── Générateur ──────────────────────────────────────────────────────────

    @Test
    fun `seance par defaut - echauffement, force puis circuit, temps total respecte`() {
        val s = SessionSettings(split = mapOf(Equipment.BODYWEIGHT to 40, Equipment.WEIGHTS to 30, Equipment.STRAPS to 30))
        assertEquals(60, s.totalMinutes)
        repeat(30) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(board, s)
            assertEquals(3, plan.force.size)
            assertEquals(4, plan.forceSets)
            // Tri-set : 3 × 4 × (40 + 40) − 40 + 15 = 935 s (environ 16 min), dans les 20 min réservées.
            assertEquals(935, plan.forceSeconds())
            // Au plus un exercice unilatéral par tri-set.
            assertTrue(plan.force.count { it.exercise.unilateral } <= 1)
            assertTrue(plan.estimatedSeconds() <= s.totalMinutes * 60)
            // Le circuit prend le reste : un bloc de plus ne tiendrait pas.
            assertTrue(plan.estimatedSeconds() + SessionGenerator.circuitBlockSeconds(s) > s.totalMinutes * 60)
            val phases = Timeline.build(plan)
            val sections = phases.map { it.section }
            assertEquals(Section.WARMUP, sections.first())
            val firstForce = sections.indexOf(Section.FORCE)
            val firstCircuit = sections.indexOf(Section.CIRCUIT)
            assertTrue(firstForce in 1 until firstCircuit)
            assertTrue(sections.drop(firstCircuit).all { it == Section.CIRCUIT })
            // Durée réelle : préparation et transition après l'échauffement en plus, comme avant.
            assertEquals(plan.estimatedSeconds() + Timeline.GET_READY_SEC + maxOf(s.transitionSec, Timeline.GET_READY_SEC), Timeline.totalSeconds(phases))
        }
    }

    @Test
    fun `les exercices Force servent aussi au circuit, sans revenir apres le bloc force, aucun CIRCUIT dans le bloc force`() {
        val all = settings(Equipment.BODYWEIGHT to 20, Equipment.WEIGHTS to 20, Equipment.PULLUP_BAR to 20, Equipment.STRAPS to 20, Equipment.BAND to 20)
        repeat(40) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(board, all)
            assertTrue(plan.force.isNotEmpty())
            // Aucun exercice du bloc force de la séance ne revient dans le circuit.
            val forceIds = plan.force.map { it.exercise.id }.toSet()
            assertTrue(plan.blockExercises.none { it.exercise.id in forceIds })
            assertTrue(plan.force.all { it.exercise.block == Block.FORCE && it.section == Section.FORCE && it.exercise.level >= 3 })
            assertTrue(plan.warmup.none { it.block == Block.FORCE })
            val keys = (plan.force + plan.blockExercises).map { it.exercise.key }
            assertEquals(keys.size, keys.toSet().size)
        }
    }

    @Test
    fun `temps total respecte pour toutes les durees et tous les reglages`() {
        for (minutes in listOf(15, 20, 30, 45, 60, 90, 120)) {
            for (fm in listOf(5, 10, 20, 40, 60)) {
                for (sets in listOf(1, 3, 5)) {
                    val s = SessionSettings(
                        split = mapOf(Equipment.WEIGHTS to 50, Equipment.STRAPS to 50),
                        totalMinutes = minutes, forceMinutes = fm, forceSets = sets, forceExercises = 4,
                    )
                    val plan = SessionGenerator(Random(minutes + fm + sets)).generate(board, s)
                    assertTrue(plan.blocks.isNotEmpty())
                    if (plan.force.isNotEmpty()) {
                        assertTrue("$minutes min / force $fm", plan.forceSeconds() <= fm * 60)
                        assertTrue("$minutes min / force $fm", plan.estimatedSeconds() <= minutes * 60)
                    }
                }
            }
        }
    }

    @Test
    fun `un tirage, une poussee, un exercice de jambes quand le materiel le permet`() {
        repeat(30) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(board, settings(Equipment.WEIGHTS to 100))
            assertEquals(listOf(Movement.PULL, Movement.PUSH, Movement.LEGS), plan.force.map { Movement.of(it.exercise) })
            assertTrue(plan.force.all { it.equipment == Equipment.WEIGHTS && !it.complement })
        }
    }

    @Test
    fun `le split de materiel est respecte dans le bloc force`() {
        val s = settings(Equipment.WEIGHTS to 70, Equipment.STRAPS to 30)
        repeat(30) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(board, s)
            val counts = plan.force.groupingBy { it.equipment }.eachCount()
            assertEquals(mapOf(Equipment.WEIGHTS to 2, Equipment.STRAPS to 1), counts)
        }
    }

    @Test
    fun `barre seulement si Bar est cochee`() {
        repeat(30) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(board, settings(Equipment.BODYWEIGHT to 50, Equipment.STRAPS to 50))
            assertTrue(plan.force.none { it.exercise.isBar })
        }
        val withBar = (0 until 30).flatMap { seed ->
            SessionGenerator(Random(seed)).generate(board, settings(Equipment.PULLUP_BAR to 50, Equipment.WEIGHTS to 50)).force
        }
        assertTrue(withBar.any { it.exercise.isBar })
    }

    @Test
    fun `aucun exercice Force pour le materiel - circuit seul avec message`() {
        val noForce = board.map { it.copy(block = Block.CIRCUIT) }
        val s = settings(Equipment.STRAPS to 100)
        val plan = SessionGenerator(Random(1)).generate(noForce, s)
        assertTrue(plan.forceSkipped)
        assertTrue(plan.force.isEmpty())
        assertEquals(0, plan.forceSeconds())
        // Le circuit prend tout le temps : autant de blocs que sans bloc force.
        assertEquals(SessionGenerator.blockCount(s.copy(forceEnabled = false)), plan.blocks.size)
        assertTrue(Timeline.build(plan).none { it.section == Section.FORCE })
    }

    @Test
    fun `bloc force desactive - comportement d'avant, tous les exercices au circuit`() {
        val s = settings(Equipment.PULLUP_BAR to 100).copy(forceEnabled = false, totalMinutes = 45)
        val plan = SessionGenerator(Random(3)).generate(board, s)
        assertTrue(plan.force.isEmpty())
        assertFalse(plan.forceSkipped)
        assertEquals(SessionGenerator.blockCount(s, 0), plan.blocks.size)
        assertTrue(plan.blockExercises.any { it.exercise.block == Block.FORCE })
    }

    @Test
    fun `rotation - les exercices de force des 2 dernieres seances sont ecartes s'il reste d'autres choix`() {
        val s = settings(Equipment.WEIGHTS to 100)
        val gen = SessionGenerator(Random(5))
        val first = gen.generate(board, s)
        val second = gen.generate(board, s, Rotation.from(listOf(first.force.map { it.exercise.id }), emptyMap()))
        assertTrue(second.force.none { it.exercise.id in first.force.map { f -> f.exercise.id } })
    }

    @Test
    fun `les deux marques se cumulent - exercices Force tires dans le circuit, cases vides comblees`() {
        val s = settings(Equipment.WEIGHTS to 50, Equipment.STRAPS to 50)
        val inCircuit = (0 until 40).flatMap { seed -> SessionGenerator(Random(seed)).generate(board, s).blockExercises }
        assertTrue(inCircuit.any { it.exercise.block == Block.FORCE })
        // Poids, bas, niveau 4 : seul le Kettlebell Half Pistol Squat (marqué Force) tient cette case.
        assertTrue(inCircuit.any { it.exercise.name == "Kettlebell Half Pistol Squat" && it.level == 4 })
    }

    @Test
    fun `moins de tours quand le temps manque, puis moins d'exercices`() {
        val s = SessionSettings(forceMinutes = 10)
        // 3 × 4 × 80 − 40 + 15 = 935 s et 3 × 3 tours = 695 s > 600 s : on garde les 3 mouvements sur 2 tours.
        assertEquals(ForceBlock.Format(3, 2), ForceBlock.format(s, 3, 10_000))
        assertTrue(ForceBlock.seconds(3, 2, s) <= 600)
        assertEquals(ForceBlock.Format(3, 4), ForceBlock.format(SessionSettings(), 3, 10_000))
        assertNull(ForceBlock.format(SessionSettings(forceEnabled = false), 3, 10_000))
        assertNull(ForceBlock.format(SessionSettings(), 0, 10_000))
        // 5 min : 3 exercices × 1 tour = 215 s.
        assertEquals(ForceBlock.Format(3, 1), ForceBlock.format(SessionSettings(forceMinutes = 5), 3, 10_000))
        // 2 min : un seul exercice, un tour (40 + 15 = 55 s ; 2 exercices × 1 tour = 135 s > 120 s).
        assertEquals(ForceBlock.Format(1, 1), ForceBlock.format(SessionSettings(forceMinutes = 2), 3, 120))
    }

    @Test
    fun `enchainement du bloc force en tri-set - rotation des exercices, repos apres chacun`() {
        val s = SessionSettings()
        val ex = (1..3).map { PlannedExercise(Exercise(it.toLong(), "F$it", Category.WEIGHTS, Zone.UPPER, 3, block = Block.FORCE), Equipment.WEIGHTS, Zone.UPPER, true, section = Section.FORCE) }
        val circuit = Zone.entries.map { z -> PlannedExercise(Exercise(10L + z.number, "C$z", Category.WEIGHTS, z, 2), Equipment.WEIGHTS, z, false) }
        val plan = WorkoutPlan(s, emptyList(), listOf(circuit), force = ex, forceSets = 4)
        val phases = Timeline.build(plan)
        val forceEfforts = phases.filter { it.type == PhaseType.EFFORT && it.section == Section.FORCE }
        assertEquals(12, forceEfforts.size)
        assertTrue(forceEfforts.all { it.durationSec == 40 })
        val order = forceEfforts.map { it.exercise!!.name to it.set }
        assertEquals((1..4).flatMap { r -> listOf("F1" to r, "F2" to r, "F3" to r) }, order)
        // Repos de 40 s après chaque exercice, sauf le dernier (transition vers le circuit).
        val rests = phases.filter { it.type == PhaseType.REST }
        assertEquals(11, rests.size)
        assertTrue(rests.all { it.durationSec == 40 })
        val forcePhases = phases.filter { it.section == Section.FORCE && it.type != PhaseType.GET_READY } +
            phases.filter { it.type == PhaseType.TRANSITION && it.section == Section.CIRCUIT && it.block == 0 && it.position == -1 }
        assertEquals(plan.forceSeconds(), forcePhases.sumOf { it.durationSec })
        assertEquals(935, plan.forceSeconds())
        // Annonces : le tour au premier exercice de chaque tour, puis le circuit.
        val circuitStart = phases.indexOfFirst { it.section == Section.CIRCUIT }
        assertTrue(Timeline.script(phases, circuitStart).values.any { it.contains("Circuit block") })
        val firstForce = phases.indexOfFirst { it.type == PhaseType.EFFORT && it.section == Section.FORCE }
        assertTrue(Timeline.script(phases, firstForce)[0]!!.startsWith("Round 1. F1"))
        val secondForce = phases.indexOfFirst { it.type == PhaseType.EFFORT && it.section == Section.FORCE && it.exercise?.name == "F2" }
        assertTrue(Timeline.script(phases, secondForce)[0]!!.startsWith("F2, go!"))
        val round2 = phases.indexOfFirst { it.type == PhaseType.EFFORT && it.section == Section.FORCE && it.set == 2 }
        assertTrue(Timeline.script(phases, round2)[0]!!.startsWith("Round 2. F1"))

        val withWarmup = WorkoutPlan(s, listOf(Exercise(99, "W", Category.WARMUP, Zone.FULL, 1)), listOf(circuit), force = ex, forceSets = 4)
        val wp = Timeline.build(withWarmup)
        val i = wp.indexOfFirst { it.section == Section.FORCE }
        assertEquals(PhaseType.TRANSITION, wp[i].type)
        assertTrue(Timeline.script(wp, i)[0]!!.contains("Strength block"))
    }

    @Test
    fun `six exercices - deux tri-sets l'un apres l'autre`() {
        val s = SessionSettings(forceExercises = 6, forceSets = 2, forceMinutes = 60)
        val ex = (1..6).map { PlannedExercise(Exercise(it.toLong(), "F$it", Category.WEIGHTS, Zone.UPPER, 3, block = Block.FORCE), Equipment.WEIGHTS, Zone.UPPER, true, section = Section.FORCE) }
        val circuit = Zone.entries.map { z -> PlannedExercise(Exercise(10L + z.number, "C$z", Category.WEIGHTS, z, 2), Equipment.WEIGHTS, z, false) }
        val order = Timeline.build(WorkoutPlan(s, emptyList(), listOf(circuit), force = ex, forceSets = 2))
            .filter { it.type == PhaseType.EFFORT && it.section == Section.FORCE }.map { it.exercise!!.name }
        assertEquals(listOf("F1", "F2", "F3", "F1", "F2", "F3", "F4", "F5", "F6", "F4", "F5", "F6"), order)
    }

    @Test
    fun `au plus un exercice unilateral par tri-set, au tirage comme au changement`() {
        val all = settings(Equipment.BODYWEIGHT to 20, Equipment.WEIGHTS to 20, Equipment.PULLUP_BAR to 20, Equipment.STRAPS to 20, Equipment.BAND to 20)
        val heavy = settings(Equipment.STRAPS to 100)
        for (s in listOf(all, heavy, all.copy(forceExercises = 6, forceMinutes = 40, totalMinutes = 90))) {
            repeat(60) { seed ->
                val gen = SessionGenerator(Random(seed))
                var plan = gen.generate(board, s)
                assertTrue(plan.force.isNotEmpty())
                for (g in plan.force.chunked(3)) assertTrue(g.map { it.exercise.name }.toString(), g.count { it.exercise.unilateral } <= 1)
                repeat(5) { k ->
                    plan = gen.swapForce(plan, k % plan.force.size, board) ?: plan
                    for (g in plan.force.chunked(3)) assertTrue(g.count { it.exercise.unilateral } <= 1)
                }
            }
        }
    }

    @Test
    fun `reglages enregistres avant le tri-set - passage une fois aux valeurs du tri-set`() {
        val old = SessionSettings(totalMinutes = 45, forceMinutes = 25, forceExercises = 4, forceSets = 3, forceEffortSec = 45, forceRestSec = 75)
        val json = SessionJson.json.encodeToString(SessionSettings.serializer(), old)
            .replace(",\"forceDefaults\":1", "")
        val migrated = SessionJson.json.decodeFromString(SessionSettings.serializer(), json).withCurrentForceDefaults()
        assertEquals(listOf(3, 4, 40, 40), listOf(migrated.forceExercises, migrated.forceSets, migrated.forceEffortSec, migrated.forceRestSec))
        assertEquals(45, migrated.totalMinutes)
        assertEquals(25, migrated.forceMinutes)
        // Ensuite, les réglages choisis par l'utilisateur sont gardés.
        val custom = migrated.copy(forceSets = 3)
        assertEquals(custom, custom.withCurrentForceDefaults())
    }

    @Test
    fun `import - block lu, absent ou inconnu = circuit, echauffement toujours circuit`() {
        val json = """[
            {"id": 1, "name": "Kettlebell Goblet Squat", "cat": "poids", "col": 2, "diff": 3, "block": "force"},
            {"id": 2, "name": "Kettlebell Swing", "cat": "poids", "col": 4, "diff": 2, "block": "circuit"},
            {"id": 3, "name": "Dumbbell Bicep Curl", "cat": "poids", "col": 1, "diff": 1},
            {"id": 4, "name": "Arm Circles", "cat": "echauffement", "col": 1, "diff": 1, "block": "force"},
            {"id": 5, "name": "TRX Row", "cat": "sangles", "col": 1, "diff": 1, "block": "???"}
        ]"""
        val list = ExerciseImporter.parseBoardJson(json)
        assertEquals(listOf(Block.FORCE, Block.CIRCUIT, Block.CIRCUIT, Block.CIRCUIT, Block.CIRCUIT), list.map { it.block })
    }

    @Test
    fun `plan et exercices realises - block et section sur chaque exercice, relecture des anciennes seances`() {
        val plan = SessionGenerator(Random(2)).generate(board, settings(Equipment.WEIGHTS to 100))
        val text = SessionJson.encodePlan(plan)
        val obj = Json.parseToJsonElement(text).jsonObject
        assertTrue(obj["warmup"]!!.jsonArray.all { it.jsonObject["section"]!!.jsonPrimitive.content == "warmup" })
        assertTrue(obj["force"]!!.jsonArray.all {
            it.jsonObject["section"]!!.jsonPrimitive.content == "force" &&
                it.jsonObject["exercise"]!!.jsonObject["block"]!!.jsonPrimitive.content == "force"
        })
        assertTrue(obj["blocks"]!!.jsonArray.flatMap { it.jsonArray }.all { it.jsonObject["section"]!!.jsonPrimitive.content == "circuit" })
        assertEquals(plan, SessionJson.decodePlan(text))

        val done = listOf(DoneExercise(plan.warmup.first(), Section.WARMUP), DoneExercise(plan.force.first().exercise, Section.FORCE))
        val doneText = SessionJson.encodeDone(done)
        assertEquals(done.map { it.exercise }, SessionJson.decodeDone(doneText))
        assertEquals(done, SessionJson.decodeDoneSections(doneText))

        // Séance enregistrée avant le bloc force : ni block, ni section, ni bloc force.
        val old = """{"settings":{"split":{"BODYWEIGHT":100},"totalMinutes":45,"effortSec":45,"transitionSec":15,"pauseSec":90,"warmup":true},
            "warmup":[],"blocks":[[{"exercise":{"id":1,"name":"Squat","category":"BODYWEIGHT","zone":"LOWER","level":2},"equipment":"BODYWEIGHT","zone":"LOWER","hardSlot":false}]]}"""
        val p = SessionJson.decodePlan(old)
        assertTrue(p.force.isEmpty())
        assertEquals(Block.CIRCUIT, p.blocks[0][0].exercise.block)
        assertEquals(45, p.settings.totalMinutes)
        val oldDone = """[{"id":1,"name":"Squat","category":"BODYWEIGHT","zone":"LOWER","level":2}]"""
        assertEquals(Section.CIRCUIT, SessionJson.decodeDoneSections(oldDone).single().section)
    }

    // ── Migration de la base ────────────────────────────────────────────────

    @Test
    fun `migration 4 vers 5 - colonne block en circuit, historique, favoris et lastDone gardes`() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { c ->
            c.createStatement().use { st ->
                // Schéma de la version 4 (tel que Room le crée).
                st.execute(
                    "CREATE TABLE exercises (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, category TEXT NOT NULL, " +
                        "zone INTEGER NOT NULL, level INTEGER NOT NULL, cues TEXT NOT NULL, unilateral INTEGER NOT NULL, " +
                        "halfway INTEGER NOT NULL DEFAULT 1, lastDone INTEGER, favorite INTEGER NOT NULL DEFAULT 0)"
                )
                st.execute(
                    "CREATE TABLE sessions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, startedAt INTEGER NOT NULL, endedAt INTEGER NOT NULL, " +
                        "activeSec INTEGER NOT NULL, completed INTEGER NOT NULL, planJson TEXT NOT NULL, doneJson TEXT NOT NULL)"
                )
                st.execute("CREATE TABLE favorites (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, createdAt INTEGER NOT NULL, planJson TEXT NOT NULL)")
                st.execute("INSERT INTO exercises VALUES (7, 'Kettlebell Goblet Squat', 'poids', 2, 3, 'Chest up', 0, 1, 1700000000000, 1)")
                st.execute("INSERT INTO exercises VALUES (8, 'Arm Circles', 'echauffement', 1, 1, '', 0, 1, NULL, 0)")
                st.execute("INSERT INTO sessions VALUES (1, 10, 20, 600, 1, '{}', '[]')")
                st.execute("INSERT INTO favorites VALUES (1, 'Lundi', 5, '{}')")

                Migrations.SQL_4_5.forEach(st::execute)

                st.executeQuery("SELECT id, name, category, cues, lastDone, favorite, halfway, block FROM exercises ORDER BY id").use { r ->
                    assertTrue(r.next())
                    assertEquals(7, r.getInt("id"))
                    assertEquals("Kettlebell Goblet Squat", r.getString("name"))
                    assertEquals("Chest up", r.getString("cues"))
                    assertEquals(1700000000000L, r.getLong("lastDone"))
                    assertEquals(1, r.getInt("favorite"))
                    assertEquals(1, r.getInt("halfway"))
                    assertEquals("circuit", r.getString("block"))
                    assertTrue(r.next())
                    assertEquals("circuit", r.getString("block"))
                    assertFalse(r.next())
                }
                st.executeQuery("SELECT COUNT(*) FROM sessions").use { r -> r.next(); assertEquals(1, r.getInt(1)) }
                st.executeQuery("SELECT name FROM favorites").use { r -> r.next(); assertEquals("Lundi", r.getString(1)) }
                // Colonne obligatoire, « circuit » par défaut pour une nouvelle ligne.
                st.executeQuery("SELECT dflt_value, \"notnull\" FROM pragma_table_info('exercises') WHERE name = 'block'").use { r ->
                    assertTrue(r.next())
                    assertEquals("'circuit'", r.getString(1))
                    assertEquals(1, r.getInt(2))
                }
                st.execute("INSERT INTO exercises (name, category, zone, level, cues, unilateral) VALUES ('X', 'pdc', 1, 1, '', 0)")
                st.executeQuery("SELECT block FROM exercises WHERE name = 'X'").use { r -> r.next(); assertEquals("circuit", r.getString(1)) }
            }
        }
    }
}

class ForceLevelTest {
    @Test
    fun `un exercice Force de niveau 1-2 n'est jamais propose dans le bloc force`() {
        val easy = (1..6).map { Exercise(it.toLong(), "Easy $it Squat", Category.BODYWEIGHT, Zone.LOWER, 2, block = Block.FORCE) }
        val hard = Exercise(10, "Hard Squat", Category.BODYWEIGHT, Zone.LOWER, 3, block = Block.FORCE)
        val circuit = Zone.entries.flatMap { z -> (1..4).map { l -> Exercise(100L + z.number * 10 + l, "C$z$l", Category.BODYWEIGHT, z, l) } }
        repeat(20) { seed ->
            val plan = SessionGenerator(kotlin.random.Random(seed)).generate(easy + hard + circuit, SessionSettings())
            assertEquals(listOf("Hard Squat"), plan.force.map { it.exercise.name })
        }
        // Aucun exercice Force difficile : circuit seul avec message.
        val plan = SessionGenerator(kotlin.random.Random(1)).generate(easy + circuit, SessionSettings())
        assertTrue(plan.forceSkipped && plan.force.isEmpty())
    }
}
