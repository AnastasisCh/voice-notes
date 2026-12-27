package gr.voicenotes.ml

import gr.voicenotes.data.NotesDao
import gr.voicenotes.data.VectorRow
import gr.voicenotes.domain.Category
import gr.voicenotes.domain.CategoryMatcher
import gr.voicenotes.domain.cleanTranscript
import gr.voicenotes.jni.EmbedderNative
import gr.voicenotes.jni.WhisperNative
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Half of the cores: the other half are the slow ones on most phones, and would hold the rest back. */
private val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)

/** Speech to text. The model is in memory only from the start of a recording until its text is ready. */
class Transcriber(private val store: ModelStore) {
    private val lock = Mutex()
    private var handle = 0L

    private fun open(): Long {
        if (handle == 0L) handle = store.whisper()?.let { WhisperNative.load(it.path) } ?: 0L
        return handle
    }

    /** Loads the model while the person is still speaking. */
    suspend fun warmUp() = withContext(Dispatchers.Default) { lock.withLock { open() != 0L } }

    /** Null when the model could not run. [hint] holds words to expect, such as "Key Vault". */
    suspend fun transcribe(samples: FloatArray, hint: String): String? = withContext(Dispatchers.Default) {
        lock.withLock {
            val h = open()
            if (h == 0L) null
            else WhisperNative.transcribe(h, samples, "el", hint.toByteArray(), threads)?.let { cleanTranscript(String(it, Charsets.UTF_8)) }
        }
    }

    suspend fun release() = withContext(Dispatchers.Default) {
        lock.withLock {
            if (handle != 0L) WhisperNative.free(handle)
            handle = 0L
        }
    }
}

data class Suggestion(val categoryId: Long?, val scores: List<CategoryMatcher.Score>)

/** Chooses the category by meaning, with EmbeddingGemma. */
class Categorizer(private val store: ModelStore, private val dao: NotesDao, private val scope: CoroutineScope) {
    private val lock = Mutex()
    private var handle = 0L
    private var closing: Job? = null
    private val anchors = HashMap<String, FloatArray>()

    private fun open(): Boolean {
        if (handle == 0L) handle = store.embeddings()?.let { EmbedderNative.load(it.path, threads) } ?: 0L
        return handle != 0L
    }

    // The prefix is the one that the model was trained with for this job.
    private fun embed(text: String): FloatArray? = EmbedderNative.embed(handle, "task: classification | query: $text".toByteArray())

    /** Null when the model is not on the phone. */
    suspend fun suggest(text: String, categories: List<Category>): Suggestion? = withContext(Dispatchers.Default) {
        lock.withLock {
            if (text.isBlank() || !open()) return@withLock null
            val note = embed(text) ?: return@withLock null
            val examples = dao.examples().groupBy { it.categoryId }
            val profiles = categories.map { c ->
                CategoryMatcher.Profile(
                    c.id,
                    CategoryMatcher.anchorTexts(c).mapNotNull { t -> anchors[t] ?: embed(t)?.also { anchors[t] = it } },
                    examples[c.id].orEmpty().take(CategoryMatcher.EXAMPLES).map { it.vector.toFloats() },
                )
            }
            closeLater()
            val ranked = CategoryMatcher.rank(note, profiles)
            Suggestion(CategoryMatcher.pick(ranked), ranked)
        }
    }

    /** Turns saved notes into examples for the next time. Only what the person saved counts, never a guess. */
    fun learn() {
        scope.launch(Dispatchers.Default) {
            lock.withLock {
                val pending = dao.withoutVector(CategoryMatcher.EXAMPLES)
                if (pending.isEmpty() || !open()) return@withLock
                for (n in pending) embed(n.text)?.let { dao.insert(VectorRow(n.id, it.toBytes())) }
                closeLater()
            }
        }
    }

    /** Stays for a minute, for several notes in a row, and then gives the memory back. */
    private fun closeLater() {
        closing?.cancel()
        closing = scope.launch(Dispatchers.Default) {
            delay(60_000)
            lock.withLock {
                if (handle != 0L) EmbedderNative.free(handle)
                handle = 0L
            }
        }
    }
}

private fun FloatArray.toBytes(): ByteArray =
    ByteBuffer.allocate(size * 4).order(ByteOrder.LITTLE_ENDIAN).also { it.asFloatBuffer().put(this) }.array()

private fun ByteArray.toFloats(): FloatArray =
    FloatArray(size / 4).also { ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(it) }
