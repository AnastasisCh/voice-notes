package gr.voicenotes.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

private val short = listOf("Δευ", "Τρί", "Τετ", "Πέμ", "Παρ", "Σάβ", "Κυρ")
private val full = listOf("Δευτέρα", "Τρίτη", "Τετάρτη", "Πέμπτη", "Παρασκευή", "Σάββατο", "Κυριακή")
private val months = listOf(
    "Ιανουαρίου", "Φεβρουαρίου", "Μαρτίου", "Απριλίου", "Μαΐου", "Ιουνίου",
    "Ιουλίου", "Αυγούστου", "Σεπτεμβρίου", "Οκτωβρίου", "Νοεμβρίου", "Δεκεμβρίου",
)

fun LocalDate.shortName() = short[dayOfWeek.value - 1]
fun LocalDate.fullName() = full[dayOfWeek.value - 1]
fun LocalDate.longLabel() = "${fullName()} $dayOfMonth ${months[monthValue - 1]}"

fun weekOf(day: LocalDate): List<LocalDate> {
    val monday = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return List(7) { monday.plusDays(it.toLong()) }
}

fun weekLabel(week: List<LocalDate>): String {
    val (a, b) = week.first() to week.last()
    val start = if (a.month == b.month) "${a.dayOfMonth}" else "${a.dayOfMonth} ${months[a.monthValue - 1]}"
    return "$start έως ${b.dayOfMonth} ${months[b.monthValue - 1]}"
}

fun dayTitle(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Σήμερα"
    today.plusDays(1) -> "Αύριο"
    today.minusDays(1) -> "Χθες"
    else -> day.fullName()
}

fun LocalTime.label(): String = "%02d:%02d".format(java.util.Locale.ROOT, hour, minute)

fun List<LocalTime>.label(): String = when (size) {
    0 -> ""
    1 -> first().label()
    else -> dropLast(1).joinToString(", ") { it.label() } + " και " + last().label()
}

/** When a note was spoken: "Σήμερα, 08:15" or "21 Δεκεμβρίου, 08:15". */
fun spokenAt(millis: Long, today: LocalDate, zone: ZoneId): String {
    val at = Instant.ofEpochMilli(millis).atZone(zone)
    val day = at.toLocalDate()
    val name = when (day) {
        today -> "Σήμερα"
        today.minusDays(1) -> "Χθες"
        else -> "${day.dayOfMonth} ${months[day.monthValue - 1]}"
    }
    return "$name, ${at.toLocalTime().label()}"
}
