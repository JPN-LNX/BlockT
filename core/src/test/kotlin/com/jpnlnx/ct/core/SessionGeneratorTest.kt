package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.random.Random

class SessionGeneratorTest {

    private val board: List<Exercise> = ExerciseImporter.parseBoardJson(
        File("../app/src/main/assets/exercise_board.json").readText()
    )

    /** Circuit seul, comme avant le bloc force (les tests du bloc force sont dans ForceBlockTest). */
    private fun settings(vararg split: Pair<Equipment, Int>, minutes: Int = 45) =
        SessionSettings(split = split.toMap(), totalMinutes = minutes, forceEnabled = false)

    @Test
    fun `la base integree contient les 367 exercices du 7 decembre et 28 etirements`() {
        assertEquals(482, board.size)
        assertEquals(482, board.map { it.id }.toSet().size)
        assertEquals(111, board.count { it.category == Category.BODYWEIGHT })
        assertEquals(41, board.count { it.category == Category.BAR })
        assertEquals(41, board.count { it.isBar })
        assertEquals(101, board.count { it.category == Category.WEIGHTS })
        assertEquals(92, board.count { it.category == Category.STRAPS })
        assertEquals(56, board.count { it.category == Category.BAND })
        assertEquals(50, board.count { it.category == Category.WARMUP })
        assertEquals(31, board.count { it.category == Category.COOLDOWN })
        // 10 échauffements inspirés du yoga vinyasa, sur les 4 zones.
        val yoga = board.filter { it.category == Category.WARMUP && it.id in 544L..553L }
        assertEquals(10, yoga.size)
        assertEquals(Zone.entries.toSet(), yoga.map { it.zone }.toSet())
        // Noms des exercices avec matériel : en anglais, ils commencent par le matériel.
        val prefixes = mapOf(
            Category.BAR to listOf("Bar"), Category.WEIGHTS to listOf("Dumbbell", "Kettlebell"),
            Category.STRAPS to listOf("Suspensions"), Category.BAND to listOf("Band"),
        )
        for (e in board) prefixes[e.category]?.let { p -> assertTrue(e.name, p.any { e.name.startsWith("$it ") }) }
        assertTrue(board.none { e -> e.name.any { it in "éèàç()" } })
    }

    @Test
    fun `bar - les exercices Bar Band Assisted sortent avec la barre seule`() {
        val assisted = board.filter { it.name.startsWith("Bar Band Assisted") }
        assertEquals(10, assisted.size)
        assertTrue(assisted.all { Equipment.PULLUP_BAR.accepts(it) && it.availableWith(listOf(Equipment.PULLUP_BAR)) })
    }

    @Test
    fun `echauffement - pas d'elastique ni de barre si le materiel n'est pas coche`() {
        val needs = board.filter { it.category == Category.WARMUP && it.extraEquipment.isNotEmpty() }.map { it.name }.toSet()
        assertEquals(setOf("Band Pull-Apart", "Band External Rotation", "Bar Scapular Pull-Ups"), needs)
        repeat(30) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(board, settings(Equipment.BODYWEIGHT to 100))
            assertTrue(plan.warmup.none { it.name in needs })
        }
        val all = settings(Equipment.BODYWEIGHT to 40, Equipment.PULLUP_BAR to 30, Equipment.BAND to 30)
        assertTrue((0 until 60).any { seed -> SessionGenerator(Random(seed)).generate(board, all).warmup.any { it.name in needs } })
    }

    @Test
    fun `nombre de blocs selon la duree totale`() {
        // 45 min, échauffement 5 min, bloc = 4×45 + 3×15 + 90 = 315 s → 2400 / 315 = 7 blocs.
        assertEquals(7, SessionGenerator.blockCount(SessionSettings(totalMinutes = 45, forceEnabled = false)))
        assertEquals(1, SessionGenerator.blockCount(SessionSettings(totalMinutes = 5, forceEnabled = false)))
        // 20 min sans échauffement, bloc = 4×60 + 3×30 + 120 = 450 s → 1200 / 450 = 2 blocs.
        assertEquals(2, SessionGenerator.blockCount(SessionSettings(totalMinutes = 20, warmup = false, forceEnabled = false, effortSec = 60, transitionSec = 30, pauseSec = 120)))
    }

    @Test
    fun `pyramide de niveaux - 1, 2, 3, 4 jusqu'au milieu puis 4, 3, 2, 1, quelle que soit la longueur`() {
        assertEquals(listOf(1), SessionGenerator.blockLevels(1))
        assertEquals(listOf(1, 1), SessionGenerator.blockLevels(2))
        assertEquals(listOf(1, 2, 1), SessionGenerator.blockLevels(3))
        assertEquals(listOf(1, 2, 2, 1), SessionGenerator.blockLevels(4))
        assertEquals(listOf(1, 2, 3, 3, 2, 1), SessionGenerator.blockLevels(6))
        assertEquals(listOf(1, 2, 3, 4, 3, 2, 1), SessionGenerator.blockLevels(7))
        assertEquals(listOf(1, 2, 3, 4, 4, 3, 2, 1), SessionGenerator.blockLevels(8))
        assertEquals(listOf(1, 2, 3, 3, 4, 4, 3, 3, 2, 1), SessionGenerator.blockLevels(10))
        for (n in 1..30) {
            val l = SessionGenerator.blockLevels(n)
            assertEquals(n, l.size)
            assertEquals(l, l.reversed())
            assertEquals(1, l.first())
            if (n >= 7) assertEquals(4, l.max())
            // Montée sans redescente avant le milieu, et jamais plus d'un niveau d'écart d'un bloc au suivant
            // au-delà de 7 blocs.
            val up = l.take((n + 1) / 2)
            assertEquals(up, up.sorted())
            if (n >= 7) assertTrue(l.zipWithNext().all { (a, b) -> kotlin.math.abs(a - b) <= 1 })
        }
        assertEquals(listOf(1, 2, 3, 4), SessionGenerator.levelOrder(1))
        assertEquals(listOf(4, 3, 2, 1), SessionGenerator.levelOrder(4))
        assertEquals(listOf(2, 1, 3, 4), SessionGenerator.levelOrder(2))
        assertEquals(listOf(3, 2, 4, 1), SessionGenerator.levelOrder(3))
    }

    @Test
    fun `chaque bloc suit l'ordre haut bas core full body, ses 4 exercices au niveau du bloc`() {
        repeat(20) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(board, settings(Equipment.BODYWEIGHT to 50, Equipment.WEIGHTS to 50))
            val levels = SessionGenerator.blockLevels(plan.blocks.size)
            assertEquals(listOf(1, 2, 3, 4, 3, 2, 1), levels)
            plan.blocks.forEachIndexed { b, block ->
                assertEquals(Zone.entries, block.map { it.zone })
                assertEquals(Zone.entries, block.map { it.exercise.zone })
                assertTrue(block.all { it.level == levels[b] && it.hardSlot == (levels[b] >= 3) })
                // Le niveau du bloc, ou à défaut un niveau voisin.
                assertTrue("bloc $b", block.all { kotlin.math.abs(it.exercise.level - levels[b]) <= 1 })
            }
            val exact = plan.blockExercises.count { it.exercise.level == it.level }
            assertTrue("$exact / ${plan.blockExercises.size}", exact >= plan.blockExercises.size * 3 / 4)
        }
    }

    @Test
    fun `pas deux fois le meme exercice tant que le materiel coche en a d'autres`() {
        repeat(30) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(
                board, settings(Equipment.BAND to 50, Equipment.PULLUP_BAR to 50, minutes = 90)
            )
            // Barre et élastique n'ont pas assez d'exercices pour 90 min : répétition seulement une fois la zone épuisée.
            assertRepeatsOnlyWhenExhausted(plan, board)
        }
    }

    @Test
    fun `les exercices de barre ne sortent que si la barre est cochee`() {
        repeat(30) { seed ->
            val combos = listOf(
                settings(Equipment.BODYWEIGHT to 100, minutes = 60),
                settings(Equipment.STRAPS to 100, minutes = 60),
                settings(Equipment.BAND to 60, Equipment.WEIGHTS to 40, minutes = 60),
            )
            for (s in combos) {
                val plan = SessionGenerator(Random(seed)).generate(board, s)
                assertTrue(plan.blockExercises.none { it.exercise.isBar })
            }
        }
        val withBar = SessionGenerator(Random(1)).generate(board, settings(Equipment.PULLUP_BAR to 100))
        assertTrue(withBar.blockExercises.any { it.exercise.isBar })
    }

    @Test
    fun `barre seule - les emplacements bas du corps passent au complement poids du corps`() {
        val plan = SessionGenerator(Random(3)).generate(board, settings(Equipment.PULLUP_BAR to 100))
        for (block in plan.blocks) {
            val lower = block[1]
            assertEquals(Category.BODYWEIGHT, lower.exercise.category)
            assertFalse(lower.exercise.isBar)
            assertTrue(lower.complement)
            assertEquals(lower.hardSlot, lower.exercise.isHard)
        }
        // Les exercices de barre utilisés ne sont pas marqués comme complément.
        assertTrue(plan.blockExercises.filter { it.exercise.isBar }.none { it.complement })
    }

    @Test
    fun `niveau absent pour un materiel - niveau voisin du meme materiel, en dessous d'abord`() {
        // Sangles, zone Bas, sans aucun exercice de niveau 4 : le bloc de niveau 4 prend un niveau 3 des sangles.
        val lib = board.filterNot { it.category == Category.STRAPS && it.zone == Zone.LOWER && it.level == 4 }
        repeat(10) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(lib, settings(Equipment.STRAPS to 100))
            val lower = plan.blocks.map { it[1] }
            assertTrue(lower.all { it.equipment == Equipment.STRAPS && !it.complement })
            val top = lower.filter { it.level == 4 }
            assertEquals(1, top.size)
            assertTrue(top.all { it.exercise.level == 3 })
        }
    }

    @Test
    fun `la repartition suit les pourcentages demandes`() {
        repeat(20) { seed ->
            val s = settings(Equipment.WEIGHTS to 50, Equipment.STRAPS to 50)
            val plan = SessionGenerator(Random(seed)).generate(board, s)
            val n = plan.blockExercises.size
            assertEquals(28, n)
            val weights = plan.blockExercises.count { it.equipment == Equipment.WEIGHTS }
            val straps = plan.blockExercises.count { it.equipment == Equipment.STRAPS }
            assertEquals(n, weights + straps)
            // 14 / 14 visés ; un emplacement facile peut passer à l'autre matériel quand l'un n'a plus de facile dans la zone.
            assertTrue("seed $seed : $weights / $straps", kotlin.math.abs(weights - 14) <= 2)
        }
        repeat(20) { seed ->
            val s = settings(Equipment.BODYWEIGHT to 70, Equipment.STRAPS to 30)
            val plan = SessionGenerator(Random(seed)).generate(board, s)
            assertEquals(mapOf(Equipment.BODYWEIGHT to 71, Equipment.STRAPS to 29), plan.actualSplit())
        }
    }

    @Test
    fun `barre - la part demandee est tenue seance apres seance, malgre la rotation`() {
        // 60 min, 50 s / 15 s / 1 min 30 : 40 places (pas de pause après le dernier bloc) ; 10 % de barre = 4 places.
        val s = SessionSettings(
            split = mapOf(Equipment.BODYWEIGHT to 30, Equipment.WEIGHTS to 30, Equipment.PULLUP_BAR to 10, Equipment.STRAPS to 30),
            totalMinutes = 60, effortSec = 50, transitionSec = 15, forceEnabled = false,
        )
        repeat(5) { seed ->
            val gen = SessionGenerator(Random(seed))
            val history = mutableListOf<List<Long>>()
            repeat(8) { session ->
                val plan = gen.generate(board, s, Rotation.from(history, emptyMap()))
                history.add(0, plan.blockExercises.map { it.exercise.id })
                assertEquals(40, plan.blockExercises.size)
                assertEquals("seed $seed, séance $session", 4, plan.blockExercises.count { it.equipment == Equipment.PULLUP_BAR })
                assertTrue(plan.blockExercises.none { it.complement })
            }
        }
    }

    @Test
    fun `seance sangles 40 - elastique 40 - barre 20 de 60 min sans pause - les parts sont tenues`() {
        // 50 s / 15 s, pas de pause entre blocs : 13 blocs, 52 places ; 20 % de barre = 10 places. Un bloc de moins
        // (48 places, 10 de barre) quand les transitions allongées pour régler les sangles font trop dépasser la durée.
        val s = SessionSettings(
            split = mapOf(Equipment.STRAPS to 40, Equipment.BAND to 40, Equipment.PULLUP_BAR to 20),
            totalMinutes = 60, effortSec = 50, transitionSec = 15, pauseSec = 0, forceEnabled = false,
        )
        repeat(5) { seed ->
            val gen = SessionGenerator(Random(seed))
            val history = mutableListOf<List<Long>>()
            repeat(6) { session ->
                val plan = gen.generate(board, s, Rotation.from(history, emptyMap()))
                history.add(0, plan.blockExercises.map { it.exercise.id })
                assertTrue(plan.blockExercises.size in setOf(48, 52))
                val counts = plan.blockExercises.groupingBy { it.equipment }.eachCount()
                // Une place Élastique sans exercice de son niveau peut passer à un autre matériel coché (complément) :
                // la barre a au plus une place de plus que sa part.
                val bar = Split.allocate(s.split, plan.blockExercises.size).getValue(Equipment.PULLUP_BAR)
                assertTrue("seed $seed, séance $session : ${counts[Equipment.PULLUP_BAR]}", counts[Equipment.PULLUP_BAR] in bar..bar + 1)
                assertTrue(plan.blockExercises.none { it.complement })
            }
        }
    }

    @Test
    fun `barre - au-dela de ses 7 exercices, les places restantes passent aux autres materiels`() {
        // Bibliothèque réduite aux 7 exercices de barre d'origine.
        val lib = board.filter { !it.isBar || it.id in 258..457 }
        assertEquals(7, lib.count { it.isBar })
        repeat(10) { seed ->
            val s = settings(Equipment.BODYWEIGHT to 60, Equipment.PULLUP_BAR to 40, minutes = 60)
            val plan = SessionGenerator(Random(seed)).generate(lib, s)
            assertEquals(7, plan.blockExercises.count { it.equipment == Equipment.PULLUP_BAR })
        }
    }

    @Test
    fun `chaque materiel travaille toutes les zones`() {
        repeat(20) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(
                board, settings(Equipment.WEIGHTS to 40, Equipment.STRAPS to 30, Equipment.BAND to 30)
            )
            for (eq in listOf(Equipment.WEIGHTS, Equipment.STRAPS, Equipment.BAND)) {
                val zones = plan.blockExercises.filter { it.equipment == eq }.map { it.zone }.toSet()
                assertEquals("seed $seed $eq", Zone.entries.toSet(), zones)
            }
        }
    }

    @Test
    fun `chaque exercice correspond au materiel qui lui est attribue`() {
        repeat(20) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(
                board, settings(Equipment.BODYWEIGHT to 20, Equipment.WEIGHTS to 20, Equipment.PULLUP_BAR to 20, Equipment.STRAPS to 20, Equipment.BAND to 20, minutes = 60)
            )
            for (p in plan.blockExercises) assertTrue(p.equipment.accepts(p.exercise))
            assertTrue(plan.blockExercises.none { it.complement })
        }
    }

    @Test
    fun `rotation - les exercices des 2 dernieres seances sont ecartes tant qu'il reste d'autres choix`() {
        val gen = SessionGenerator(Random(7))
        val s = settings(Equipment.BODYWEIGHT to 100, minutes = 20)
        val first = gen.generate(board, s)
        val second = gen.generate(board, s, Rotation.from(listOf(first.blockExercises.map { it.exercise.id }), emptyMap()))
        val firstIds = first.blockExercises.map { it.exercise.id }.toSet()
        // Pyramide : le niveau exact passe avant la rotation. Un exercice de la séance précédente ne revient
        // que s'il ne reste aucun autre exercice de sa zone et de son niveau.
        val usedKeys = second.blockExercises.map { it.exercise.key }.toSet()
        for (pe in second.blockExercises.filter { it.exercise.id in firstIds }) {
            val other = board.filter {
                Equipment.BODYWEIGHT.accepts(it) && it.zone == pe.zone && it.level == pe.exercise.level &&
                    it.id !in firstIds && it.key !in usedKeys
            }
            assertTrue(pe.exercise.name, other.isEmpty())
        }
        assertTrue(second.blockExercises.count { it.exercise.id in firstIds } < second.blockExercises.size / 2)
    }

    @Test
    fun `rotation - une categorie trop petite reprend ses exercices recents avant le complement`() {
        // Élastique, zone Core : 2 faciles et 2 difficiles. Tout est récent, mais l'élastique reste utilisé.
        val bandIds = board.filter { it.category == Category.BAND }.map { it.id }
        val plan = SessionGenerator(Random(2)).generate(
            board, settings(Equipment.BAND to 100, minutes = 20), Rotation(bandIds.toSet(), emptyMap())
        )
        assertTrue(plan.blockExercises.all { it.equipment == Equipment.BAND && !it.complement })
    }

    @Test
    fun `rotation - le tirage favorise les exercices les moins recents`() {
        // Poids : pas de hauteur de sangles, qui passe avant les moins récents (choix du 25 décembre 2026).
        val lower = board.filter { Equipment.WEIGHTS.accepts(it) && it.zone == Zone.UPPER && it.level == 1 }
        val oldest = lower.first()
        val lastDone = board.associate { it.id to 1_000_000L } + (oldest.id to 10L)
        val plan = SessionGenerator(Random(9)).generate(
            board, settings(Equipment.WEIGHTS to 100, minutes = 15), Rotation(emptySet(), lastDone)
        )
        assertEquals(oldest, plan.blocks[0][0].exercise)
    }

    @Test
    fun `echauffement - 10 exercices de la categorie echauffement couvrant les 4 zones, doux d'abord`() {
        repeat(20) { seed ->
            val w = SessionGenerator(Random(seed)).warmup(board)
            assertEquals(10, w.size)
            assertEquals(10, w.toSet().size)
            assertTrue(w.all { it.category == Category.WARMUP })
            assertEquals(Zone.entries.toSet(), w.map { it.zone }.toSet())
            assertEquals(w.map { it.level }.sorted(), w.map { it.level })
        }
        val noWarmup = SessionGenerator().generate(board, SessionSettings(warmup = false, forceEnabled = false))
        assertTrue(noWarmup.warmup.isEmpty())
    }

    @Test
    fun `changer - meme zone, meme difficulte, materiel coche, hors seance`() {
        val gen = SessionGenerator(Random(4))
        val plan = gen.generate(board, settings(Equipment.STRAPS to 50, Equipment.WEIGHTS to 50))
        val before = plan.blocks[1][2]
        val after = gen.swap(plan, 1, 2, board)
        assertNotNull(after)
        val replaced = after!!.blocks[1][2]
        assertNotEquals(before.exercise.id, replaced.exercise.id)
        assertEquals(before.zone, replaced.exercise.zone)
        assertEquals(before.exercise.isHard, replaced.exercise.isHard)
        assertTrue(replaced.equipment in listOf(Equipment.STRAPS, Equipment.WEIGHTS))
        assertTrue(replaced.equipment.accepts(replaced.exercise))
        assertTrue(plan.blockExercises.none { it.exercise.id == replaced.exercise.id })
    }

    @Test
    fun `base vide en dehors du poids du corps - la seance est toujours generee`() {
        val onlyBodyweight = board.filter { it.category == Category.BODYWEIGHT || it.category == Category.WARMUP }
        val plan = SessionGenerator(Random(1)).generate(onlyBodyweight, settings(Equipment.STRAPS to 100))
        assertTrue(plan.blockExercises.all { it.complement && it.exercise.category == Category.BODYWEIGHT })
    }

    @Test
    fun `pas deux exercices au nom quasi identique dans une seance`() {
        // La base contient « Spiderman Push-Ups » et « Spider-Man Push-Ups ».
        repeat(50) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(board, settings(Equipment.BODYWEIGHT to 100, minutes = 120))
            // Pyramide : une répétition du bon niveau (± 1) passe avant un inédit de niveau éloigné (22 décembre 2026).
            assertRepeatsOnlyWhenExhausted(plan, board) { p, e -> kotlin.math.abs(e.level - p.level) <= 1 }
        }
    }

    private fun withFavorites(vararg names: String) =
        board.map { if (it.name in names) it.copy(favorite = true) else it }

    @Test
    fun `favoris - proposes a chaque seance, malgre la rotation, sur une place de leur zone et difficulte`() {
        val favs = listOf("Kettlebell Swing", "Suspensions Row", "Kettlebell Windmill", "Diamond Push-Ups")
        val base = withFavorites(*favs.toTypedArray())
        val ids = base.filter { it.favorite }.map { it.id }.toSet()
        repeat(30) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(
                base,
                settings(Equipment.WEIGHTS to 50, Equipment.STRAPS to 50),
                Rotation(recentIds = ids, lastDone = emptyMap()),
            )
            val placed = plan.blockExercises.filter { it.exercise.favorite }
            // Diamond Push-Ups (Poids du corps) n'est pas proposé : son matériel n'est pas coché.
            assertEquals(setOf("Kettlebell Swing", "Suspensions Row", "Kettlebell Windmill"), placed.map { it.exercise.name }.toSet())
            placed.forEach {
                assertEquals(it.zone, it.exercise.zone)
                assertEquals(it.hardSlot, it.exercise.isHard)
                assertFalse(it.complement)
            }
            val weights = plan.blockExercises.count { it.equipment == Equipment.WEIGHTS }
            assertTrue(kotlin.math.abs(weights - 14) <= 2)
        }
    }

    @Test
    fun `aleatoire - les favoris n'ont plus de priorite et suivent la rotation`() {
        // « Suspensions Face Pull » plutôt que « Suspensions Row » : il ne reste que 2 exercices Haut de niveau 1 en Sangles.
        val favs = listOf("Kettlebell Swing", "Suspensions Face Pull", "Kettlebell Windmill")
        val base = withFavorites(*favs.toTypedArray())
        val ids = base.filter { it.favorite }.map { it.id }.toSet()
        repeat(30) { seed ->
            val plan = SessionGenerator(Random(seed)).generate(
                base,
                settings(Equipment.WEIGHTS to 50, Equipment.STRAPS to 50).copy(exerciseChoice = ExerciseChoice.RANDOM),
                Rotation(recentIds = ids, lastDone = emptyMap()),
            )
            // Rotation construite à la main : des exercices écartés restent écartés, favoris compris.
            assertTrue(plan.blockExercises.none { it.exercise.favorite })
        }
    }

    @Test
    fun `rotation - seule la seance precedente du meme format est ecartee, hors favoris`() {
        val previous = Rotation.Previous(FormatKey.CIRCUIT, listOf(1L, 2L, 3L))
        // Même format : les exercices de la séance précédente sont écartés, sauf le favori.
        assertEquals(setOf(1L, 3L), Rotation.from(previous, FormatKey.CIRCUIT, emptyMap(), favorites = setOf(2L)).recentIds)
        // Autre format (Movement Pattern compris) : rien n'est écarté.
        assertTrue(Rotation.from(previous, FormatKey.TABATA, emptyMap()).recentIds.isEmpty())
        assertTrue(Rotation.from(previous, FormatKey.MOVEMENT_PATTERN, emptyMap()).recentIds.isEmpty())
        // Aucune séance : rien n'est écarté ; les dates de dernière réalisation sont gardées.
        val lastDone = mapOf(1L to 5L)
        assertTrue(Rotation.from(null, FormatKey.CIRCUIT, lastDone).recentIds.isEmpty())
        assertEquals(lastDone, Rotation.from(previous, FormatKey.TABATA, lastDone).lastDone)
    }

    @Test
    fun `aleatoire - un favori fait a la seance precedente peut ressortir`() {
        val favs = listOf("Kettlebell Swing", "Suspensions Face Pull", "Kettlebell Windmill")
        val base = withFavorites(*favs.toTypedArray())
        val favIds = base.filter { it.favorite }.map { it.id }.toSet()
        val s = settings(Equipment.WEIGHTS to 50, Equipment.STRAPS to 50).copy(exerciseChoice = ExerciseChoice.RANDOM)
        val rotation = Rotation.from(Rotation.Previous(s.formatKey, base.map { it.id }), s.formatKey, emptyMap(), favIds)
        assertTrue(rotation.recentIds.none { it in favIds })
        val seen = (0 until 30).flatMap { seed ->
            SessionGenerator(Random(seed)).generate(base, s, rotation).blockExercises.filter { it.exercise.favorite }
        }
        assertTrue(seen.isNotEmpty())
    }

    @Test
    fun `favoris - en surnombre, les moins recents passent d'abord`() {
        // 10 min = 1 bloc : une seule place Haut facile, pour 2 favoris Haut faciles en Sangles.
        val names = listOf("Suspensions Row", "Suspensions External Rotation Rows")
        val base = withFavorites(*names.toTypedArray())
        val byName = base.associateBy { it.name }
        val lastDone = mapOf(byName.getValue("Suspensions Row").id to 300L, byName.getValue("Suspensions External Rotation Rows").id to 200L)
        val plan = SessionGenerator(Random(1)).generate(base, settings(Equipment.STRAPS to 100, minutes = 10), Rotation(emptySet(), lastDone))
        assertEquals("Suspensions External Rotation Rows", plan.blocks[0][0].exercise.name)
    }
}
