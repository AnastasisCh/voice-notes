package gr.voicenotes.ml

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

enum class Model(val fileName: String, val url: String, val megabytes: Int, val magic: String) {
    WHISPER_SMALL("ggml-small-q5_1.bin", "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small-q5_1.bin", 190, "lmgg"),
    WHISPER_BASE("ggml-base-q5_1.bin", "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base-q5_1.bin", 60, "lmgg"),
    EMBEDDINGS(
        "embeddinggemma-300M-Q8_0.gguf",
        "https://huggingface.co/ggml-org/embeddinggemma-300M-GGUF/resolve/main/embeddinggemma-300M-Q8_0.gguf", 334, "GGUF",
    ),
}

sealed interface ModelState {
    data object Missing : ModelState
    data class Downloading(val progress: Float, val waitingForWifi: Boolean) : ModelState
    data object Ready : ModelState
    data class Failed(val reason: String) : ModelState
}

/** The system downloads the models, so a download goes on when the app is closed. */
class ModelStore(private val context: Context, private val scope: CoroutineScope) {
    private val prefs = context.getSharedPreferences("models", Context.MODE_PRIVATE)
    private val downloads = context.getSystemService(DownloadManager::class.java)
    private val _states = MutableStateFlow<Map<Model, ModelState>>(Model.entries.associateWith { ModelState.Missing })
    val states: StateFlow<Map<Model, ModelState>> = _states

    init {
        scope.launch(Dispatchers.IO) {
            for (m in Model.entries) {
                if (file(m)?.exists() == true) set(m, ModelState.Ready)
                else if (prefs.contains(m.name)) follow(m)
            }
        }
    }

    /** The speech model to use: the better one when both are there. */
    fun whisper(): File? = ready(Model.WHISPER_SMALL) ?: ready(Model.WHISPER_BASE)
    fun embeddings(): File? = ready(Model.EMBEDDINGS)

    private fun ready(m: Model): File? = file(m)?.takeIf { it.exists() }
    private fun dir(): File? = context.getExternalFilesDir("models")
    private fun file(m: Model): File? = dir()?.let { File(it, m.fileName) }
    private fun part(m: Model): File? = dir()?.let { File(it, m.fileName + ".part") }
    private fun set(m: Model, s: ModelState) = _states.update { it + (m to s) }

    fun download(m: Model) {
        if (_states.value[m] is ModelState.Downloading || _states.value[m] == ModelState.Ready) return
        val part = part(m) ?: return set(m, ModelState.Failed("Δεν βρίσκω τον χώρο αποθήκευσης."))
        set(m, ModelState.Downloading(0f, false))
        scope.launch(Dispatchers.IO) {
            part.delete()
            val free = part.parentFile?.usableSpace ?: 0
            if (free < m.megabytes * 1_100_000L) {
                set(m, ModelState.Failed("Δεν φτάνει ο χώρος. Θέλει ${m.megabytes} MB."))
                return@launch
            }
            val request = DownloadManager.Request(Uri.parse(m.url))
                .setTitle(m.fileName)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setAllowedOverMetered(false)
                .setDestinationUri(Uri.fromFile(part))
            prefs.edit().putLong(m.name, downloads.enqueue(request)).apply()
            follow(m)
        }
    }

    fun delete(m: Model) {
        scope.launch(Dispatchers.IO) {
            if (prefs.contains(m.name)) downloads.remove(prefs.getLong(m.name, 0))
            prefs.edit().remove(m.name).apply()
            part(m)?.delete()
            file(m)?.delete()
            set(m, ModelState.Missing)
        }
    }

    private fun follow(m: Model) {
        set(m, ModelState.Downloading(0f, false))
        scope.launch(Dispatchers.IO) {
            val id = prefs.getLong(m.name, 0)
            while (prefs.getLong(m.name, 0) == id && prefs.contains(m.name)) {
                val done = downloads.query(DownloadManager.Query().setFilterById(id)).use { c ->
                    if (c == null || !c.moveToFirst()) {
                        // Cancelled from the notification.
                        finish(m, ModelState.Missing)
                        return@use true
                    }
                    fun long(column: String) = c.getLong(c.getColumnIndexOrThrow(column))
                    val reason = long(DownloadManager.COLUMN_REASON).toInt()
                    when (long(DownloadManager.COLUMN_STATUS).toInt()) {
                        DownloadManager.STATUS_SUCCESSFUL -> { accept(m); true }
                        DownloadManager.STATUS_FAILED -> {
                            finish(m, ModelState.Failed("Το κατέβασμα απέτυχε (κωδικός $reason). Δοκίμασε ξανά."))
                            true
                        }
                        else -> {
                            val total = long(DownloadManager.COLUMN_TOTAL_SIZE_BYTES).takeIf { it > 0 } ?: (m.megabytes * 1_000_000L)
                            val got = long(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                            val waiting = reason == DownloadManager.PAUSED_QUEUED_FOR_WIFI || reason == DownloadManager.PAUSED_WAITING_FOR_NETWORK
                            val paused = long(DownloadManager.COLUMN_STATUS).toInt() == DownloadManager.STATUS_PAUSED
                            set(m, ModelState.Downloading((got.toFloat() / total).coerceIn(0f, 1f), paused && waiting))
                            false
                        }
                    }
                }
                if (done) break
                delay(700)
            }
        }
    }

    /** A login page or half a file must not count as a model. */
    private fun accept(m: Model) {
        val part = part(m)
        val target = file(m)
        val good = part != null && target != null && part.length() > m.megabytes * 900_000L &&
            part.inputStream().use { s -> ByteArray(4).let { s.read(it) == 4 && String(it, Charsets.US_ASCII) == m.magic } }
        if (good && part!!.renameTo(target!!)) return finish(m, ModelState.Ready)
        part?.delete()
        finish(m, ModelState.Failed("Το αρχείο που κατέβηκε δεν είναι σωστό. Δοκίμασε ξανά."))
    }

    private fun finish(m: Model, s: ModelState) {
        prefs.edit().remove(m.name).apply()
        set(m, s)
    }
}
