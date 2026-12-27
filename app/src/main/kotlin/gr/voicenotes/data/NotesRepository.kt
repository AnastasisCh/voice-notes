package gr.voicenotes.data

import gr.voicenotes.domain.Category
import gr.voicenotes.domain.Entry
import gr.voicenotes.domain.Kind
import gr.voicenotes.domain.Note
import gr.voicenotes.domain.NoteGroup
import gr.voicenotes.domain.buildEntries
import gr.voicenotes.reminders.Reminders
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.LocalTime

class NotesRepository(private val dao: NotesDao, private val reminders: Reminders) {
    val entries: Flow<List<Entry>> = combine(dao.observeNotes(), dao.observeGroups()) { notes, groups ->
        buildEntries(notes.map { it.toNote() }, groups.map { NoteGroup(it.id, LocalDate.ofEpochDay(it.day), it.categoryId) })
    }
    val categories: Flow<List<Category>> = dao.observeCategories().map { rows -> rows.map { Category(it.id, it.name, it.description) } }

    suspend fun add(note: Note): Long {
        val id = dao.insert(note.toRow())
        reminders.sync(note.copy(id = id))
        return id
    }

    suspend fun update(note: Note) {
        val old = dao.note(note.id) ?: return
        if (old.text != note.text) dao.deleteVector(note.id)
        dao.update(note.toRow())
        reminders.sync(note)
    }

    suspend fun delete(id: Long) {
        dao.removeNote(id)
        reminders.cancel(id)
    }

    suspend fun setDone(entry: Entry, done: Boolean) {
        val todo = entry.notes.filter { it.kind == Kind.TODO }
        dao.setDone(todo.map { it.id }, done)
        todo.forEach { reminders.sync(it.copy(done = done)) }
    }

    suspend fun join(source: Entry, target: Entry) = dao.join(
        target = GroupRow(day = target.date.toEpochDay(), categoryId = target.categoryId),
        targetGroupId = target.group?.id,
        sourceGroupId = source.group?.id,
        noteIds = (source.notes + target.notes).map { it.id },
    )

    suspend fun split(groupId: Long) = dao.split(groupId)

    suspend fun saveCategory(category: Category): Long {
        val row = CategoryRow(category.id, category.name, category.description)
        if (category.id == 0L) return dao.insert(row)
        dao.update(row)
        return category.id
    }

    suspend fun deleteCategory(id: Long) = dao.deleteCategory(id)
}

fun NoteRow.toNote() = Note(
    id = id,
    text = text,
    date = LocalDate.ofEpochDay(day),
    time = minute?.let { LocalTime.of(it / 60, it % 60) },
    kind = if (isNote) Kind.NOTE else Kind.TODO,
    done = done,
    categoryId = categoryId,
    groupId = groupId,
    createdAt = createdAt,
)

private fun Note.toRow() = NoteRow(
    id = id,
    text = text,
    day = date.toEpochDay(),
    minute = time?.let { it.hour * 60 + it.minute },
    isNote = kind == Kind.NOTE,
    done = done,
    categoryId = categoryId,
    groupId = groupId,
    createdAt = createdAt,
)
