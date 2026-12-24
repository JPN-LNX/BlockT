package com.jpnlnx.ct.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Références bibliographiques de l'onglet Sources. */
class SourcesTest {
    @Test
    fun `une fiche par format et une pour le bloc force`() {
        assertEquals(SourceTopic.entries.toSet(), Sources.sheets.map { it.topic }.toSet())
        assertEquals(SourceTopic.entries.size, Sources.sheets.size)
        FormatKey.entries.forEach { Sources.of(it) }
        assertEquals(SourceTopic.MOVEMENT_PATTERN, Sources.of(FormatKey.MOVEMENT_PATTERN).topic)
    }

    @Test
    fun `chaque fiche a au moins un livre et des ISBN valides`() {
        Sources.sheets.forEach { sheet ->
            assertTrue(sheet.topic.name, sheet.books.isNotEmpty())
            sheet.books.forEach { b ->
                b.isbn?.let { assertTrue("${b.title} : $it", Sources.isValidIsbn13(it)) }
                assertTrue(b.year in 1950..2026)
            }
        }
    }

    @Test
    fun `pyramide sans source directe`() {
        assertEquals(Evidence.NONE, Sources.of(SourceTopic.PYRAMID).evidence)
    }

    @Test
    fun `citation sur une ligne`() {
        assertEquals(
            "Izumi Tabata, Tabata Training: The Science and History of HIIT, Elsevier, 2022, ISBN 978-0-323-91302-7.",
            Sources.of(SourceTopic.TABATA).books.single().citation(),
        )
        assertTrue(Sources.isValidIsbn13("978-1-4925-5212-3"))
    }
}
