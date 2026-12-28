package gr.voicenotes

import android.app.Application
import gr.voicenotes.audio.Recorder
import gr.voicenotes.data.NotesDb
import gr.voicenotes.data.NotesRepository
import gr.voicenotes.ml.Categorizer
import gr.voicenotes.ml.CloudTranscriber
import gr.voicenotes.ml.ModelStore
import gr.voicenotes.ml.Transcriber
import gr.voicenotes.reminders.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class NotesApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val dao by lazy { NotesDb.open(this).dao() }
    val reminders by lazy { Reminders(this, dao) }
    val repository by lazy { NotesRepository(dao, reminders) }
    val models by lazy { ModelStore(this, scope) }
    val recorder by lazy { Recorder(scope) }
    val cloud by lazy { CloudTranscriber(this) }
    val transcriber by lazy { Transcriber(models) }
    val categorizer by lazy { Categorizer(models, dao, scope) }
}
