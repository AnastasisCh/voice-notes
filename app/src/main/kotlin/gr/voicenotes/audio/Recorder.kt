package gr.voicenotes.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Records into memory in the form that Whisper wants: 16 kHz, one channel. No audio file is ever written. */
class Recorder(private val scope: CoroutineScope) {
    private var record: AudioRecord? = null
    private var job: Job? = null
    private val chunks = mutableListOf<ShortArray>()
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level

    /** The caller has checked the permission. False when another app holds the microphone. */
    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (job != null) return false
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return false
        val r = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(min, RATE),
        )
        if (r.state != AudioRecord.STATE_INITIALIZED) {
            r.release()
            return false
        }
        r.startRecording()
        if (r.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
            r.release()
            return false
        }
        chunks.clear()
        record = r
        job = scope.launch(Dispatchers.IO) {
            val buffer = ShortArray(RATE / 10)
            while (isActive) {
                val n = r.read(buffer, 0, buffer.size)
                if (n < 0) break
                if (n == 0) continue
                chunks += buffer.copyOf(n)
                var peak = 0
                for (i in 0 until n) peak = maxOf(peak, abs(buffer[i].toInt()))
                _level.value = peak / 32768f
            }
        }
        return true
    }

    /** Samples in -1..1, or an empty array when nothing but silence was heard. */
    suspend fun stop(): FloatArray {
        close()
        // Whisper refuses less than a second, so a short word gets silence after it.
        val size = chunks.sumOf { it.size }
        val samples = FloatArray(maxOf(size, RATE + RATE / 5))
        var at = 0
        var peak = 0f
        for (chunk in chunks) for (s in chunk) {
            val v = s / 32768f
            samples[at++] = v
            peak = maxOf(peak, abs(v))
        }
        chunks.clear()
        return if (peak < SILENCE) FloatArray(0) else samples
    }

    suspend fun cancel() {
        close()
        chunks.clear()
    }

    private suspend fun close() {
        job?.cancelAndJoin()
        job = null
        record?.let {
            runCatching { it.stop() }
            it.release()
        }
        record = null
        _level.value = 0f
    }

    companion object {
        const val RATE = 16_000
        const val MAX_SECONDS = 300
        private const val SILENCE = 0.002f
    }
}
