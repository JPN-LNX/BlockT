package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionReviewTest {
    private fun ex(id: Long, cat: Category = Category.BODYWEIGHT) = Exercise(id, "Ex$id", cat, Zone.UPPER, 2)
    private fun planned(id: Long) = PlannedExercise(ex(id), Equipment.BODYWEIGHT, Zone.UPPER, false)
    private val plan = WorkoutPlan(
        SessionSettings(),
        warmup = listOf(ex(100, Category.WARMUP)),
        blocks = listOf((1L..4L).map(::planned), listOf(planned(5), planned(6), planned(1), planned(7))),
    )

    @Test
    fun `faits sur prevus et exercices passes, echauffement exclu et doublons comptes une fois`() {
        val r = SessionReview.of(plan, listOf(ex(100, Category.WARMUP), ex(1), ex(2), ex(4), ex(6)))
        assertEquals(7, r.planned)
        assertEquals(4, r.done)
        assertEquals(listOf(3L, 5L, 7L), r.skipped.map { it.id })
    }

    @Test
    fun `seance complete, rien de passe`() {
        val r = SessionReview.of(plan, (1L..7L).map { ex(it) })
        assertEquals(7, r.planned)
        assertEquals(7, r.done)
        assertEquals(emptyList<Exercise>(), r.skipped)
    }

    @Test
    fun `plan illisible, seulement les exercices faits`() {
        val r = SessionReview.of(null, listOf(ex(1), ex(2)))
        assertEquals(SessionReview(2, 2, emptyList()), r)
    }
}
