package gr.voicenotes

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import gr.voicenotes.audio.Recorder
import gr.voicenotes.domain.Category
import gr.voicenotes.domain.Entry
import gr.voicenotes.domain.Kind
import gr.voicenotes.domain.Note
import gr.voicenotes.domain.findKind
import gr.voicenotes.domain.findTime
import gr.voicenotes.domain.plain
import gr.voicenotes.ml.CloudResult
import gr.voicenotes.ml.Model
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

enum class Tab { DAY, WEEK, ALL }

/** What the person checks before a new note is saved. */
data class Draft(
    val date: LocalDate,
    val text: String,
    val kind: Kind = Kind.TODO,
    val time: LocalTime? = null,
    val categoryId: Long? = null,
    val whyKind: String? = null,
    val whyTime: String? = null,
    val categoryStep: CategoryStep = CategoryStep.LOOKING,
    val scores: List<Pair<String, Int>> = emptyList(),
    /** What went wrong. */
    val notice: String? = null,
    /** Who wrote the text, when it was not the better model. */
    val info: String? = null,
)

enum class CategoryStep { LOOKING, CHOSEN, UNSURE, NO_MODEL, BY_PERSON }

sealed interface Overlay {
    data class Recording(val startedAt: Long, val offline: Boolean) : Overlay
    data object Transcribing : Overlay
    data object Review : Overlay
    data class Edit(val note: Note) : Overlay
    data class Merged(val groupId: Long) : Overlay
    data object Categories : Overlay
    data object Models : Overlay
}

/** [category] is null for a new one. [assign] receives the id of the saved category. */
data class CategoryForm(val category: Category?, val assign: ((Long) -> Unit)? = null)

class NotesViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NotesApp
    private val repository = app.repository
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    val entries = repository.entries.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val categories = repository.categories.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val models = app.models.states
    val level = app.recorder.level

    var today by mutableStateOf(LocalDate.now()); private set
    var day by mutableStateOf(LocalDate.now()); private set
    var week by mutableStateOf(LocalDate.now()); private set
    var tab by mutableStateOf(Tab.DAY); private set
    var overlay by mutableStateOf<Overlay?>(null); private set
    var draft by mutableStateOf<Draft?>(null); private set
    var form by mutableStateOf<CategoryForm?>(null); private set
    var picking by mutableStateOf<String?>(null); private set
    var deleted by mutableStateOf<Note?>(null); private set
    var hintSeen by mutableStateOf(prefs.getBoolean("hintSeen", false)); private set
    var showScores by mutableStateOf(prefs.getBoolean("showScores", false)); private set
    /** A recording that nothing could write yet. It stays until it is written, or until the person moves on. */
    var unwritten by mutableStateOf<FloatArray?>(null); private set
    private var recordingLimit: Job? = null
    private var undoWindow: Job? = null

    init {
        // Something that was spoken but not saved survives even when Android closes the app.
        val text = prefs.getString("unsaved", null)
        if (!text.isNullOrBlank()) {
            day = LocalDate.ofEpochDay(prefs.getLong("unsavedDay", today.toEpochDay()))
            review(read(text))
            viewModelScope.launch { suggestCategory(text) }
        }
    }

    private fun review(d: Draft) {
        draft = d
        overlay = Overlay.Review
        keep(d)
    }

    private fun keep(d: Draft?) = prefs.edit().apply {
        if (d == null) remove("unsaved").remove("unsavedDay")
        else putString("unsaved", d.text).putLong("unsavedDay", d.date.toEpochDay())
    }.apply()

    fun refresh() {
        val now = LocalDate.now()
        if (now == today) return
        if (day == today) day = now
        if (week == today) week = now
        today = now
    }

    fun open(target: Tab) {
        tab = target
        day = today
        if (target == Tab.WEEK) week = today
    }

    fun open(date: LocalDate) {
        day = date
        tab = Tab.DAY
    }

    fun moveWeek(by: Long) { week = week.plusWeeks(by) }
    fun close() { overlay = null }

    // Recording

    fun record() {
        picking = null
        unwritten = null
        val local = app.models.whisper() != null
        val offline = app.cloud.setUp && !app.cloud.online()
        if (!local && !app.cloud.setUp) {
            overlay = Overlay.Models
            return
        }
        if (!local && offline) {
            review(emptyDraft("Είσαι εκτός σύνδεσης, και το μοντέλο φωνής του κινητού δεν έχει κατέβει. Γράψε τη σημείωση με το πληκτρολόγιο."))
            return
        }
        if (!app.recorder.start()) {
            review(emptyDraft("Το μικρόφωνο δεν είναι διαθέσιμο. Ίσως το χρησιμοποιεί άλλη εφαρμογή."))
            return
        }
        overlay = Overlay.Recording(System.currentTimeMillis(), offline)
        if (offline || !app.cloud.setUp) viewModelScope.launch { app.transcriber.warmUp() }
        recordingLimit = viewModelScope.launch {
            delay(Recorder.MAX_SECONDS * 1000L)
            recordingLimit = null
            finishRecording()
        }
    }

    fun finishRecording() {
        if (overlay !is Overlay.Recording) return
        recordingLimit?.cancel()
        overlay = Overlay.Transcribing
        viewModelScope.launch {
            val samples = app.recorder.stop()
            transcribe(samples)
        }
    }

    fun retry() {
        val samples = unwritten ?: return
        overlay = Overlay.Transcribing
        viewModelScope.launch { transcribe(samples) }
    }

    /** The better model over the internet first, and the one on the phone when that cannot be. */
    private suspend fun transcribe(samples: FloatArray) {
        val cloud = if (samples.isEmpty()) CloudResult.Written("") else app.cloud.transcribe(samples)
        val text = if (cloud is CloudResult.Written) cloud.text else app.transcriber.transcribe(samples, hint())
        app.transcriber.release()
        if (overlay != Overlay.Transcribing) return
        val problem = when (cloud) {
            CloudResult.Offline -> "Είσαι εκτός σύνδεσης."
            is CloudResult.Failed -> "Η μεταγραφή μέσω ίντερνετ δεν έγινε: ${cloud.reason}."
            is CloudResult.Written, CloudResult.NotSetUp -> null
        }
        unwritten = samples.takeIf { text == null }
        val next = when {
            text == null && app.models.whisper() == null && problem != null -> emptyDraft("$problem Η ηχογράφηση δεν χάθηκε, δοκίμασε ξανά.")
            text == null -> emptyDraft("Το μοντέλο φωνής δεν άνοιξε. Σβήσ' το από τα Μοντέλα και κατέβασέ το ξανά.")
            text.isEmpty() -> emptyDraft("Δεν άκουσα κάτι. Γράψε τη σημείωση ή δοκίμασε ξανά.")
            else -> read(text).copy(info = problem?.let { "$it Το έγραψε το μικρό μοντέλο του κινητού, γι' αυτό έλεγξέ το." })
        }
        review(next)
        if (!text.isNullOrEmpty()) suggestCategory(text)
    }

    fun cancelRecording() {
        recordingLimit?.cancel()
        overlay = null
        viewModelScope.launch {
            app.recorder.cancel()
            app.transcriber.release()
        }
    }

    fun write() {
        unwritten = null
        review(emptyDraft(null))
    }

    /** The words of the categories help Whisper to spell English terms inside Greek speech. */
    private fun hint(): String =
        categories.value.flatMap { listOf(it.name, it.description) }.filter { it.isNotBlank() }.joinToString(", ").take(300)

    private fun emptyDraft(notice: String?) =
        Draft(date = target(), text = "", categoryStep = CategoryStep.BY_PERSON, notice = notice)

    /** A note goes to the day that is open, and to today from the other screens. */
    fun target(): LocalDate = if (tab == Tab.DAY) day else today

    private fun read(text: String): Draft {
        val time = findTime(text)
        val kind = findKind(text)
        return Draft(target(), text, kind?.value ?: Kind.TODO, time?.value, whyKind = kind?.because, whyTime = time?.because)
    }

    private suspend fun suggestCategory(text: String) {
        val list = categories.value
        val found = app.categorizer.suggest(text, list)
        val current = draft ?: return
        if (current.categoryStep != CategoryStep.LOOKING) return
        val names = list.associate { it.id to it.name }
        draft = current.copy(
            categoryId = found?.categoryId?.takeIf { it in names },
            categoryStep = when {
                found == null -> CategoryStep.NO_MODEL
                found.categoryId == null -> CategoryStep.UNSURE
                else -> CategoryStep.CHOSEN
            },
            scores = found?.scores.orEmpty().map { names[it.categoryId].orEmpty() to (it.value * 100).toInt() },
        )
    }

    fun edit(change: (Draft) -> Draft) {
        val next = draft?.let(change) ?: return
        if (next.text != draft?.text) keep(next)
        draft = next
    }

    fun discard() {
        draft = null
        unwritten = null
        overlay = null
        keep(null)
    }

    fun save() {
        val d = draft ?: return
        if (d.text.isBlank()) return
        draft = null
        unwritten = null
        overlay = null
        viewModelScope.launch {
            repository.add(
                Note(0, d.text.trim(), d.date, d.time, d.kind, categoryId = d.categoryId, createdAt = System.currentTimeMillis())
            )
            keep(null)
            app.categorizer.learn()
        }
    }

    // Saved notes

    fun tap(entry: Entry) {
        val from = picking
        when {
            from == entry.key -> Unit
            from != null -> join(from, entry.key)
            entry.group != null -> overlay = Overlay.Merged(entry.group.id)
            else -> overlay = Overlay.Edit(entry.notes.first())
        }
    }

    fun toggle(entry: Entry) { viewModelScope.launch { repository.setDone(entry, !entry.done) } }

    fun update(note: Note) {
        overlay = null
        viewModelScope.launch {
            repository.update(note)
            app.categorizer.learn()
        }
    }

    fun delete(note: Note) {
        overlay = null
        deleted = note
        viewModelScope.launch { repository.delete(note.id) }
        undoWindow?.cancel()
        undoWindow = viewModelScope.launch {
            delay(6_000)
            deleted = null
        }
    }

    fun undoDelete() {
        val note = deleted ?: return
        undoWindow?.cancel()
        deleted = null
        viewModelScope.launch {
            repository.add(note.copy(id = 0))
            app.categorizer.learn()
        }
    }

    fun startPicking(note: Note) {
        overlay = null
        viewModelScope.launch { repository.update(note) }
        picking = "n${note.id}"
    }

    fun stopPicking() { picking = null }

    fun join(fromKey: String, toKey: String) {
        picking = null
        val all = entries.value ?: return
        val from = all.firstOrNull { it.key == fromKey } ?: return
        val to = all.firstOrNull { it.key == toKey } ?: return
        if (from.key == to.key) return
        if (!hintSeen) {
            hintSeen = true
            prefs.edit().putBoolean("hintSeen", true).apply()
        }
        viewModelScope.launch { repository.join(from, to) }
    }

    fun split(groupId: Long) {
        overlay = null
        viewModelScope.launch { repository.split(groupId) }
    }

    // Categories

    fun openCategories() { overlay = Overlay.Categories }
    fun openForm(category: Category?, assign: ((Long) -> Unit)? = null) { form = CategoryForm(category, assign) }
    fun closeForm() { form = null }

    /** Returns what is wrong, or null when it was saved. */
    fun saveCategory(name: String, description: String): String? {
        val f = form ?: return null
        val clean = name.trim()
        if (clean.isEmpty()) return "Γράψε ένα όνομα."
        val taken = categories.value.any { it.id != f.category?.id && plain(it.name) == plain(clean) }
        if (taken) return "Υπάρχει ήδη κατηγορία με αυτό το όνομα."
        form = null
        viewModelScope.launch {
            val id = repository.saveCategory(Category(f.category?.id ?: 0, clean, description.trim()))
            f.assign?.invoke(id)
        }
        return null
    }

    fun deleteCategory(category: Category) {
        form = null
        edit { if (it.categoryId == category.id) it.copy(categoryId = null) else it }
        viewModelScope.launch { repository.deleteCategory(category.id) }
    }

    // Models

    fun openModels() { overlay = Overlay.Models }
    fun download(model: Model) = app.models.download(model)
    fun deleteModel(model: Model) = app.models.delete(model)
    fun changeShowScores(on: Boolean) {
        showScores = on
        prefs.edit().putBoolean("showScores", on).apply()
    }

    fun remindersEnabled() = app.reminders.enabled()
}
