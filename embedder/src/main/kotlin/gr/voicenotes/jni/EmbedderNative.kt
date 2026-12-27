package gr.voicenotes.jni

object EmbedderNative {
    init { System.loadLibrary("notes_embedder") }

    /** Returns 0 when the file is missing or is not an embedding model. */
    external fun load(path: String, threads: Int): Long

    /** UTF-8 text in, a vector of length 1 out. Null when it failed. */
    external fun embed(handle: Long, text: ByteArray): FloatArray?

    external fun free(handle: Long)
}
