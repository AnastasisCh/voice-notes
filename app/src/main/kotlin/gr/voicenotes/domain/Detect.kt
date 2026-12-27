package gr.voicenotes.domain

import java.time.LocalTime

/** What was found, and the words that it was found in, to show the person why. */
data class Found<T>(val value: T, val because: String)

private val hours = mapOf(
    "μια" to 1, "μιαμιση" to 1, "δυο" to 2, "δυομιση" to 2, "τρεισ" to 3, "τρεισημισι" to 3, "τεσσερισ" to 4, "τεσσερισημισι" to 4,
    "πεντε" to 5, "πεντεμισι" to 5, "εξι" to 6, "εξιμισι" to 6, "εφτα" to 7, "επτα" to 7, "εφταμισι" to 7, "επταμισι" to 7,
    "οχτω" to 8, "οκτω" to 8, "οχτωμισι" to 8, "οκτωμισι" to 8, "εννια" to 9, "εννεα" to 9, "εννιαμισι" to 9,
    "δεκα" to 10, "δεκαμισι" to 10, "εντεκα" to 11, "εντεκαμισι" to 11, "δωδεκα" to 12, "δωδεκαμισι" to 12,
)
private val minutes = mapOf(
    "μιση" to 30, "μισι" to 30, "τεταρτο" to 15, "πεντε" to 5, "δεκα" to 10, "εικοσι" to 20, "εικοσι πεντε" to 25,
    "5" to 5, "10" to 10, "15" to 15, "20" to 20, "25" to 25, "30" to 30,
)
private const val MINUTE_WORDS = "μιση|μισι|τεταρτο|εικοσι πεντε|εικοσι|δεκα|πεντε|30|25|20|15|10|5"
private val timePattern = Regex(
    "(?<![α-ωa-z])(?:κατα τισ|γυρω στισ|στισ|στη|στην)\\s+(\\d{1,2}(?!\\d)|[α-ω]+)" +
        "(?:[:.](\\d{2})(?!\\d)|\\s+(και|παρα)\\s+($MINUTE_WORDS)(?![α-ω\\d]))?" +
        "(?:\\s+(?:το\\s+)?(πρωι|μεσημερι|απογευμα|βραδυ))?"
)
private const val MONTHS = "ιανουαρ|φεβρουαρ|μαρτ|απριλ|μαι|ιουν|ιουλ|αυγουστ|σεπτεμβρ|οκτωβρ|νοεμβρ|δεκεμβρ"
private val dateAfter = Regex("^\\s*(?:/\\s*\\d|του\\s+(?:μηνα|$MONTHS)|(?:$MONTHS))")

/** "στις έντεκα", "στις 5 και μισή το απόγευμα", "κατά τις 11.30". Dates such as "στις 5 Μαΐου" are not times. */
fun findTime(text: String): Found<LocalTime>? {
    val source = composed(text)
    val p = plain(source)
    for (m in timePattern.findAll(p)) {
        if (dateAfter.containsMatchIn(p.substring(m.range.last + 1))) continue
        val (h, digits, sign, words, part) = m.destructured
        var hour = h.toIntOrNull() ?: hours[h] ?: continue
        var minute = when {
            digits.isNotEmpty() -> digits.toInt()
            words.isNotEmpty() -> minutes.getValue(words)
            h.toIntOrNull() == null && (h.endsWith("μισι") || h.endsWith("μιση")) -> 30
            else -> 0
        }
        if (hour > 23 || minute > 59) continue
        if (sign == "παρα") {
            if (hour == 0) continue
            hour -= 1
            minute = 60 - minute
            if (hour == 0) hour = 12
        }
        hour = when (part) {
            "πρωι" -> hour
            "μεσημερι" -> if (hour in 1..5) hour + 12 else hour
            "απογευμα" -> if (hour < 12) hour + 12 else hour
            // "δύο το βράδυ" is 02:00, "δέκα το βράδυ" is 22:00.
            "βραδυ" -> if (hour in 5..11) hour + 12 else hour
            // Nobody plans for "στις πέντε" meaning dawn without saying so.
            else -> if (hour in 1..6) hour + 12 else hour
        }
        val time = if (part == "βραδυ" && hour == 12) LocalTime.of(23, 59) else LocalTime.of(hour, minute)
        return Found(time, source.substring(m.range).trim().lowercase())
    }
    return null
}

private val noteWords = listOf("σημείωση", "απόφαση", "ιδέα")

/** Everything is something to do, unless the person called it a note, a decision or an idea. */
fun findKind(text: String): Found<Kind>? {
    val p = plain(composed(text))
    val word = noteWords.firstOrNull { Regex("(?<![α-ω])${plain(it)}(?![α-ω])").containsMatchIn(p) } ?: return null
    return Found(Kind.NOTE, word)
}
