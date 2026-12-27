package gr.voicenotes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

class EntriesTest {
    private val day = LocalDate.of(2026, 12, 23)
    private fun note(id: Long, h: Int? = null, kind: Kind = Kind.TODO, group: Long? = null, done: Boolean = false, on: LocalDate = day) =
        Note(id, "note $id", on, h?.let { LocalTime.of(it, 0) }, kind, done, groupId = group, createdAt = id)

    @Test fun `timed first, then in the order they were spoken`() {
        val e = buildEntries(listOf(note(1), note(2, 14), note(3, 9), note(4)), emptyList())
        assertEquals(listOf("n3", "n2", "n1", "n4"), e.map { it.key })
    }

    @Test fun `a merged card sits at its earliest time and shows them all`() {
        val e = buildEntries(listOf(note(1, 10), note(2, 14, group = 7), note(3, 9, group = 7), note(4, 11)), listOf(NoteGroup(7, day, null)))
        assertEquals(listOf("g7", "n1", "n4"), e.map { it.key })
        assertEquals("09:00 και 14:00", e.first().times.label())
        assertEquals(listOf(2L, 3L), e.first().notes.map { it.id })
    }

    @Test fun `a merged card follows the day of its group, not of its notes`() {
        val tomorrow = day.plusDays(1)
        val e = buildEntries(listOf(note(1, group = 7), note(2, group = 7, on = tomorrow)), listOf(NoteGroup(7, tomorrow, null)))
        assertTrue(dayContent(e, day).isEmpty)
        assertEquals(1, dayContent(e, tomorrow).todo.size)
    }

    @Test fun `a note whose group is gone shows alone`() {
        assertEquals(listOf("n1"), buildEntries(listOf(note(1, group = 9)), emptyList()).map { it.key })
    }

    @Test fun `a merged card is done when everything that can be done is done`() {
        val g = listOf(NoteGroup(7, day, null))
        fun card(vararg n: Note) = buildEntries(n.toList(), g).single()
        assertFalse(card(note(1, group = 7, done = true), note(2, group = 7)).done)
        assertTrue(card(note(1, group = 7, done = true), note(2, kind = Kind.NOTE, group = 7)).done)
        val plainNotes = card(note(1, kind = Kind.NOTE, group = 7), note(2, kind = Kind.NOTE, group = 7))
        assertEquals(Kind.NOTE, plainNotes.kind)
        assertFalse(plainNotes.done)
    }

    @Test fun `search ignores accents and looks inside merged cards`() {
        val a = note(1, group = 7).copy(text = "Να πάρω μπριζόλες")
        val e = buildEntries(listOf(a, note(2, group = 7), note(3)), listOf(NoteGroup(7, day, 5)))
        assertEquals(listOf("g7"), search(e, "ΜΠΡΙΖΟΛΕΣ", null).map { it.key })
        assertEquals(listOf("g7"), search(e, "", 5).map { it.key })
        assertTrue(search(e, "μπριζολες", 6).isEmpty())
    }

    @Test fun `labels of days and weeks`() {
        assertEquals("21 έως 27 Δεκεμβρίου", weekLabel(weekOf(day)))
        assertEquals("28 Δεκεμβρίου έως 3 Ιανουαρίου", weekLabel(weekOf(LocalDate.of(2027, 1, 1))))
        assertEquals("Τετάρτη 23 Δεκεμβρίου", day.longLabel())
        assertEquals("Αύριο", dayTitle(day.plusDays(1), day))
        assertEquals("Σήμερα, 08:15", spokenAt(day.atTime(8, 15).toInstant(ZoneOffset.UTC).toEpochMilli(), day, ZoneOffset.UTC))
    }
}
