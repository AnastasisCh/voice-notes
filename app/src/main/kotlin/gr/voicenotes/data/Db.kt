package gr.voicenotes.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "notes", indices = [Index("day"), Index("categoryId"), Index("groupId")])
data class NoteRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val day: Long,
    val minute: Int?,
    val isNote: Boolean,
    val done: Boolean,
    val categoryId: Long?,
    val groupId: Long?,
    val createdAt: Long,
)

@Entity(tableName = "merged")
data class GroupRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val categoryId: Long?,
)

@Entity(tableName = "categories")
data class CategoryRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String,
)

/** The meaning of a note as numbers. A missing row only means that it is not computed yet. */
@Entity(tableName = "vectors")
class VectorRow(
    @PrimaryKey val noteId: Long,
    val vector: ByteArray,
)

class ExampleRow(val categoryId: Long, val vector: ByteArray)
class PendingRow(val id: Long, val text: String)

@Dao
abstract class NotesDao {
    @Query("SELECT * FROM notes") abstract fun observeNotes(): Flow<List<NoteRow>>
    @Query("SELECT * FROM merged") abstract fun observeGroups(): Flow<List<GroupRow>>
    @Query("SELECT * FROM categories ORDER BY id") abstract fun observeCategories(): Flow<List<CategoryRow>>

    @Query("SELECT * FROM notes WHERE id = :id") abstract suspend fun note(id: Long): NoteRow?
    @Query("SELECT * FROM notes WHERE minute IS NOT NULL AND done = 0 AND day >= :fromDay") abstract suspend fun timed(fromDay: Long): List<NoteRow>
    @Insert abstract suspend fun insert(note: NoteRow): Long
    @Update abstract suspend fun update(note: NoteRow)
    @Query("DELETE FROM notes WHERE id = :id") abstract suspend fun deleteNote(id: Long)
    @Query("UPDATE notes SET done = :done WHERE id IN (:ids)") abstract suspend fun setDone(ids: List<Long>, done: Boolean)

    @Insert abstract suspend fun insert(group: GroupRow): Long
    @Query("DELETE FROM merged WHERE id = :id") abstract suspend fun deleteGroup(id: Long)
    @Query("UPDATE notes SET groupId = :groupId WHERE id IN (:ids)") abstract suspend fun setGroup(ids: List<Long>, groupId: Long?)
    @Query("UPDATE notes SET groupId = NULL WHERE groupId = :groupId") abstract suspend fun emptyGroup(groupId: Long)

    @Insert abstract suspend fun insert(category: CategoryRow): Long
    @Update abstract suspend fun update(category: CategoryRow)
    @Query("DELETE FROM categories WHERE id = :id") abstract suspend fun deleteCategoryRow(id: Long)
    @Query("UPDATE notes SET categoryId = NULL WHERE categoryId = :id") abstract suspend fun clearNoteCategory(id: Long)
    @Query("UPDATE merged SET categoryId = NULL WHERE categoryId = :id") abstract suspend fun clearGroupCategory(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insert(vector: VectorRow)
    @Query("DELETE FROM vectors WHERE noteId = :noteId") abstract suspend fun deleteVector(noteId: Long)
    @Query(
        "SELECT n.categoryId AS categoryId, v.vector AS vector FROM notes n JOIN vectors v ON v.noteId = n.id " +
            "WHERE n.categoryId IS NOT NULL ORDER BY n.createdAt DESC LIMIT 2000"
    )
    abstract suspend fun examples(): List<ExampleRow>
    @Query(
        "SELECT id, text FROM notes WHERE categoryId IS NOT NULL AND text != '' AND id NOT IN (SELECT noteId FROM vectors) " +
            "ORDER BY createdAt DESC LIMIT :limit"
    )
    abstract suspend fun withoutVector(limit: Int): List<PendingRow>

    /** Merges two cards. The target keeps its place: its day and its category. */
    @Transaction
    open suspend fun join(target: GroupRow, targetGroupId: Long?, sourceGroupId: Long?, noteIds: List<Long>) {
        val id = targetGroupId ?: insert(target)
        setGroup(noteIds, id)
        if (sourceGroupId != null) deleteGroup(sourceGroupId)
    }

    @Transaction
    open suspend fun split(groupId: Long) {
        emptyGroup(groupId)
        deleteGroup(groupId)
    }

    @Transaction
    open suspend fun deleteCategory(id: Long) {
        clearNoteCategory(id)
        clearGroupCategory(id)
        deleteCategoryRow(id)
    }

    @Transaction
    open suspend fun removeNote(id: Long) {
        deleteVector(id)
        deleteNote(id)
    }
}

@Database(entities = [NoteRow::class, GroupRow::class, CategoryRow::class, VectorRow::class], version = 1)
abstract class NotesDb : RoomDatabase() {
    abstract fun dao(): NotesDao

    companion object {
        fun open(context: Context): NotesDb =
            Room.databaseBuilder(context, NotesDb::class.java, "notes.db")
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        for (name in listOf("Δουλειά", "Προσωπικά", "Ψώνια", "Ιδέες")) {
                            db.execSQL("INSERT INTO categories (name, description) VALUES (?, '')", arrayOf<Any>(name))
                        }
                    }
                })
                .build()
    }
}
