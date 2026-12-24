package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExerciseSearchTest {

    @Test
    fun ignoresCaseAccentsAndHyphens() {
        assertTrue(ExerciseSearch.matches("Push-Up", "push up"))
        assertTrue(ExerciseSearch.matches("Kettlebell Swing", "SWING"))
        assertTrue(ExerciseSearch.matches("Plié Squat", "plie"))
    }

    @Test
    fun everyWordMustMatchInAnyOrder() {
        assertTrue(ExerciseSearch.matches("Kettlebell Swing", "swing kettle"))
        assertFalse(ExerciseSearch.matches("Kettlebell Swing", "swing dumbbell"))
    }

    @Test
    fun blankQueryMatchesAll() {
        assertTrue(ExerciseSearch.matches("Burpee", "  "))
    }

    @Test
    fun startsWithComesFirst() {
        val names = listOf("Dumbbell Squat", "Squat Jump", "Goblet Squat", "Air Squat", "Burpee")
        val r = ExerciseSearch.search(names, "squat") { it }
        assertEquals(listOf("Squat Jump", "Air Squat", "Dumbbell Squat", "Goblet Squat"), r)
    }
}
