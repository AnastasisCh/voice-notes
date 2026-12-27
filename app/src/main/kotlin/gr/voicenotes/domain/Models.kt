package gr.voicenotes.domain

import java.time.LocalDate
import java.time.LocalTime

enum class Kind { TODO, NOTE }

data class Note(
    val id: Long,
    val text: String,
    val date: LocalDate,
    val time: LocalTime? = null,
    val kind: Kind = Kind.TODO,
    val done: Boolean = false,
    val categoryId: Long? = null,
    val groupId: Long? = null,
    val createdAt: Long = 0,
)

/** Merged notes. The notes keep their own day and category, so splitting them restores everything. */
data class NoteGroup(val id: Long, val date: LocalDate, val categoryId: Long?)

data class Category(val id: Long, val name: String, val description: String = "")
