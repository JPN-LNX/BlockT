package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionJsonTest {
    private fun ex(id: Long) = Exercise(id, "Ex$id", Category.BODYWEIGHT, Zone.UPPER, 2)

    @Test
    fun `plan abime - tours du bloc force ramenes a une valeur raisonnable`() {
        val plan = WorkoutPlan(SessionSettings(), emptyList(), emptyList(), force = listOf(PlannedExercise(ex(1), Equipment.BODYWEIGHT, Zone.UPPER, hardSlot = false)), forceSets = 4)
        val text = SessionJson.encodePlan(plan).replace("\"forceSets\":4", "\"forceSets\":2147483647")
        val back = SessionJson.decodePlan(text)
        assertEquals(SessionJson.MAX_FORCE_SETS, back.forceSets)
        // La relance construit un nombre de phases borné.
        assert(Timeline.build(back).size < 1000)
        assertEquals(4, SessionJson.decodePlan(SessionJson.encodePlan(plan)).forceSets)
    }
}
