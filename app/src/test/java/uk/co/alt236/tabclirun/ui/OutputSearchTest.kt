package uk.co.alt236.tabclirun.ui

import androidx.compose.ui.text.AnnotatedString
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class OutputSearchTest {
    private val search = OutputSearch()
    private val chunks = listOf(AnnotatedString("First needle"), AnnotatedString("other NEEDLE"), AnnotatedString("end"))
    private val text = chunks.joinToString("\n") { it.text }

    @Test
    fun `when searching should find case insensitive matches across chunks and wrap`() {
        // GIVEN
        val first = search.find(text, chunks, "needle", 0, true)

        // WHEN
        val second = search.find(text, chunks, "needle", requireNotNull(first).offset + 1, true)
        val wrapped = search.find(text, chunks, "needle", requireNotNull(second).offset + 1, true)
        val previous = search.find(text, chunks, "needle", first.offset - 1, false)

        // THEN
        assertEquals(OutputMatch(6, 0, 6, 6), first)
        assertEquals(OutputMatch(19, 1, 6, 6), second)
        assertEquals(first, wrapped)
        assertEquals(second, previous)
    }

    @Test
    fun `when query is absent or empty should not find a match`() {
        // GIVEN / WHEN / THEN
        assertNull(search.find(text, chunks, "", 0, true))
        assertNull(search.find(text, chunks, "missing", 0, false))
    }

    @Test
    fun `when match begins on chunk boundary should map to the first chunk`() {
        // GIVEN / WHEN
        val match = search.find(text, chunks, "\nother", 0, true)

        // THEN
        assertEquals(OutputMatch(12, 0, 12, 0), match)
    }
}
