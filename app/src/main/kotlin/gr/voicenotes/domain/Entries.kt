package gr.voicenotes.domain

import java.time.LocalDate
import java.time.LocalTime

/** One card on screen: a single note, or several merged ones. */
data class Entry(
    val group: NoteGroup?,
    val notes: List<Note>,
) {
    val key: String = group?.let { "g${it.id}" } ?: "n${notes.first().id}"
    val merged: Boolean get() = group != null
    val date: LocalDate get() = group?.date ?: notes.first().date
    val categoryId: Long? get() = if (group != null) group.categoryId else notes.first().categoryId
    val times: List<LocalTime> get() = notes.mapNotNull { it.time }.distinct().sorted()
    val time: LocalTime? get() = times.firstOrNull()
    /** A merged card can be ticked off when at least one of its notes can. */
    val kind: Kind get() = if (notes.all { it.kind == Kind.NOTE }) Kind.NOTE else Kind.TODO
    val done: Boolean get() = kind == Kind.TODO && notes.filter { it.kind == Kind.TODO }.all { it.done }
    val createdAt: Long get() = notes.first().createdAt
}

private val order = compareBy<Entry>({ it.date }, { it.time ?: LocalTime.MAX }, { it.time == null }, { it.createdAt })

fun buildEntries(notes: List<Note>, groups: List<NoteGroup>): List<Entry> {
    val byGroup = groups.associateBy { it.id }
    val (inGroup, single) = notes.partition { it.groupId != null && it.groupId in byGroup }
    val merged = inGroup.groupBy { it.groupId }.map { (id, members) ->
        Entry(byGroup.getValue(id!!), members.sortedBy { it.createdAt })
    }
    return (single.map { Entry(null, listOf(it)) } + merged).sortedWith(order)
}

data class DayContent(val todo: List<Entry>, val notes: List<Entry>) {
    val left: Int get() = todo.count { !it.done }
    val isEmpty: Boolean get() = todo.isEmpty() && notes.isEmpty()
}

fun dayContent(entries: List<Entry>, day: LocalDate): DayContent {
    val (todo, notes) = entries.filter { it.date == day }.partition { it.kind == Kind.TODO }
    return DayContent(todo, notes)
}

fun search(entries: List<Entry>, query: String, categoryId: Long?): List<Entry> {
    val q = plain(query.trim())
    return entries.filter { e ->
        (categoryId == null || e.categoryId == categoryId) && (q.isEmpty() || e.notes.any { q in plain(it.text) })
    }
}
