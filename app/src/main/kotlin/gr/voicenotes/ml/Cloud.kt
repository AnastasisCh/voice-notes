package gr.voicenotes.ml

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import gr.voicenotes.BuildConfig
import gr.voicenotes.audio.M4a
import gr.voicenotes.audio.Recorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

sealed interface CloudResult {
    /** The text is empty when nothing was said. */
    data class Written(val text: String) : CloudResult
    data object Offline : CloudResult
    data class Failed(val reason: String) : CloudResult
    /** A build without the address or the key: the phone does everything, as before. */
    data object NotSetUp : CloudResult
}

/** Speech to text with Whisper large-v3-turbo, through the Worker in `notes-transcriber`. */
class CloudTranscriber(private val context: Context) {
    private val api = TranscriberApi(BuildConfig.TRANSCRIBER_URL, BuildConfig.TRANSCRIBER_KEY)
    private val network = context.getSystemService(ConnectivityManager::class.java)

    val setUp: Boolean get() = BuildConfig.TRANSCRIBER_URL.isNotEmpty() && BuildConfig.TRANSCRIBER_KEY.isNotEmpty()

    fun online(): Boolean {
        val now = network.getNetworkCapabilities(network.activeNetwork ?: return false) ?: return false
        return now.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && now.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun transcribe(samples: FloatArray): CloudResult {
        if (!setUp) return CloudResult.NotSetUp
        if (!online()) return CloudResult.Offline
        val audio = try {
            withContext(Dispatchers.Default) { M4a.encode(samples, context.cacheDir) }
        } catch (e: IllegalStateException) {
            return CloudResult.Failed("ο ήχος δεν ετοιμάστηκε")
        } catch (e: IOException) {
            return CloudResult.Failed("ο ήχος δεν ετοιμάστηκε")
        }
        // A long recording takes longer to send and to write.
        val seconds = samples.size / Recorder.RATE
        return api.transcribe(audio, limitMillis = 20_000L + seconds * 250L)
    }
}
