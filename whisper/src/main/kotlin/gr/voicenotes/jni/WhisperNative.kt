package gr.voicenotes.jni

object WhisperNative {
    init { System.loadLibrary("notes_whisper") }

    /** Returns 0 when the file is missing or is not a whisper.cpp model. */
    external fun load(path: String): Long

    /** 16 kHz mono samples in -1..1. Returns UTF-8 bytes, or null when it failed. */
    external fun transcribe(handle: Long, samples: FloatArray, language: String, prompt: ByteArray, threads: Int): ByteArray?

    external fun free(handle: Long)
}
