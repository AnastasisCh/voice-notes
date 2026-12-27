package gr.voicenotes.domain

import java.text.Normalizer

/**
 * Lower case without accents, and with one form of sigma. Every character maps to exactly
 * one character, so a position found in the result is also right in the original text.
 */
fun plain(text: String): String = buildString(text.length) {
    for (c in text) {
        val base = Normalizer.normalize(c.toString(), Normalizer.Form.NFD).first().lowercaseChar()
        append(if (base == 'ς') 'σ' else base)
    }
}

fun composed(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)

/** Whisper writes subtitle credits when it hears silence, because it was trained on subtitles. */
private val credits = listOf("authorwave", "υποτιτλοι", "ευχαριστω που παρακολουθησατε").map(::plain)

fun cleanTranscript(raw: String): String {
    val text = composed(raw).replace(Regex("\\s+"), " ").trim()
    val p = plain(text)
    val onlyCredits = text.length < 60 && credits.any { it in p }
    return if (onlyCredits || text.none { it.isLetterOrDigit() }) "" else text
}
