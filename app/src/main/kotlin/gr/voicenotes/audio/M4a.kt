package gr.voicenotes.audio

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteOrder
import kotlin.math.roundToInt

/** Makes a recording about eight times smaller before it is sent. */
object M4a {
    private const val WAIT_MICROS = 10_000L

    /** Android writes this format only to a file, so there is one in [folder] until this returns. */
    fun encode(samples: FloatArray, folder: File): ByteArray {
        val file = File.createTempFile("send", ".m4a", folder)
        try {
            write(samples, file)
            return file.readBytes()
        } finally {
            file.delete()
        }
    }

    private fun write(samples: FloatArray, file: File) {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, Recorder.RATE, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 32_000)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            try {
                copy(samples, codec, muxer)
                muxer.stop()
            } finally {
                muxer.release()
            }
        } finally {
            codec.release()
        }
    }

    private fun copy(samples: FloatArray, codec: MediaCodec, muxer: MediaMuxer) {
        val info = MediaCodec.BufferInfo()
        var sent = 0
        var allSent = false
        var track = -1
        while (true) {
            if (!allSent) {
                val i = codec.dequeueInputBuffer(WAIT_MICROS)
                if (i >= 0) {
                    val buffer = checkNotNull(codec.getInputBuffer(i)).order(ByteOrder.nativeOrder())
                    val count = minOf(buffer.remaining() / 2, samples.size - sent)
                    val time = sent * 1_000_000L / Recorder.RATE
                    repeat(count) { buffer.putShort((samples[sent + it] * 32768f).roundToInt().coerceIn(-32768, 32767).toShort()) }
                    sent += count
                    allSent = sent == samples.size
                    codec.queueInputBuffer(i, 0, count * 2, time, if (allSent) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                }
            }
            val o = codec.dequeueOutputBuffer(info, WAIT_MICROS)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(codec.outputFormat)
                muxer.start()
            } else if (o >= 0) {
                val settings = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                if (!settings && info.size > 0) muxer.writeSampleData(track, checkNotNull(codec.getOutputBuffer(o)), info)
                codec.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            }
        }
    }
}
