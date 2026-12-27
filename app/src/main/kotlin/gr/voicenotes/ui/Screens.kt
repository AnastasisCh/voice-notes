package gr.voicenotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import gr.voicenotes.NotesViewModel
import gr.voicenotes.domain.Category
import gr.voicenotes.domain.Entry
import gr.voicenotes.domain.Kind
import gr.voicenotes.domain.Note
import gr.voicenotes.domain.dayContent
import gr.voicenotes.domain.dayTitle
import gr.voicenotes.domain.fullName
import gr.voicenotes.domain.label
import gr.voicenotes.domain.longLabel
import gr.voicenotes.domain.search
import gr.voicenotes.domain.shortName
import gr.voicenotes.domain.spokenAt
import gr.voicenotes.domain.weekLabel
import gr.voicenotes.domain.weekOf
import java.time.LocalDate
import java.time.ZoneId

const val NO_CATEGORY = "Χωρίς κατηγορία"

fun List<Category>.nameOf(id: Long?) = firstOrNull { it.id == id }?.name ?: NO_CATEGORY

/** The title of a card in lists. A merged one has no text of its own. */
private fun Entry.title() = if (merged) notes.joinToString(" · ") { it.text } else notes.first().text

@Composable
fun DayScreen(vm: NotesViewModel, entries: List<Entry>, categories: List<Category>, drag: DragToMerge) {
    val content = remember(entries, vm.day) { dayContent(entries, vm.day) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    T(vm.day.longLabel(), size = 14.sp, color = C.Soft)
                    Title(dayTitle(vm.day, vm.today))
                }
                val left = when {
                    content.todo.isEmpty() -> ""
                    content.left == 0 -> "Όλα έγιναν"
                    content.left == 1 -> "Μένει 1"
                    else -> "Μένουν ${content.left}"
                }
                T(left, Modifier.padding(bottom = 4.dp), size = 14.sp, color = C.Soft)
            }
            DayStrip(vm)
        }
        // A new scroll position for every day.
        key(vm.day) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!vm.hintSeen && content.todo.size + content.notes.size > 1) {
                    T("Κράτα πατημένη μια σημείωση και σύρε την πάνω σε άλλη για να τις ενώσεις.", size = 14.sp, color = C.Soft)
                }
                if (content.todo.isNotEmpty()) Heading("Να κάνω")
                for (block in content.todo.blocks()) {
                    if (block.first().merged) key(block.first().key) { MergedCard(vm, block.first(), categories, drag) }
                    else Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(C.Card).padding(vertical = 6.dp)) {
                        for (entry in block) key(entry.key) { TodoRow(vm, entry, categories, drag) }
                    }
                }
                if (content.notes.isNotEmpty()) Heading("Σημειώσεις της ημέρας", Modifier.padding(top = 10.dp))
                for (entry in content.notes) key(entry.key) {
                    if (entry.merged) MergedCard(vm, entry, categories, drag) else NoteCard(vm, entry, categories, drag)
                }
                if (content.isEmpty) T(
                    "Δεν έχεις τίποτα για αυτή τη μέρα. Πάτα το μικρόφωνο και πες τι θέλεις να θυμάσαι.",
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 56.dp), color = C.Soft, align = TextAlign.Center,
                )
            }
        }
    }
}

/** Single rows share one white card, and a merged card interrupts it at its own time. */
private fun List<Entry>.blocks(): List<List<Entry>> = fold(mutableListOf<MutableList<Entry>>()) { out, e ->
    val last = out.lastOrNull()
    if (!e.merged && last != null && !last.first().merged) last += e else out += mutableListOf(e)
    out
}

@Composable
private fun DayStrip(vm: NotesViewModel) = Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    for (d in weekOf(vm.day)) {
        val on = d == vm.day
        val ink = if (on) Color.White else if (d == vm.today) C.Blue else C.Ink
        Column(
            Modifier.weight(1f).height(60.dp).clip(RoundedCornerShape(14.dp)).background(if (on) C.Blue else Color.Transparent)
                .selectable(on, role = Role.Tab) { vm.open(d) }
                .clearAndSetSemantics { contentDescription = d.longLabel() },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            T(d.shortName(), size = 12.sp, color = ink)
            T("${d.dayOfMonth}", size = 18.sp, color = ink, weight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Modifier.card(vm: NotesViewModel, entry: Entry, drag: DragToMerge): Modifier =
    mergeable(entry.key, entry.title(), drag, enabled = vm.picking == null, onMerge = vm::join)
        .alpha(if (drag.key == entry.key || vm.picking == entry.key) 0.4f else 1f)

/** Letting go after a long press is the end of a drag, not a tap. */
private fun NotesViewModel.tapUnlessDragging(entry: Entry, drag: DragToMerge) { if (drag.key == null) tap(entry) }

@Composable
private fun TodoRow(vm: NotesViewModel, entry: Entry, categories: List<Category>, drag: DragToMerge) {
    val note = entry.notes.first()
    Row(
        Modifier.card(vm, entry, drag).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(if (drag.over == entry.key) C.RowOver else C.Card).padding(start = 6.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tick(entry.done, note.text, { vm.toggle(entry) })
        Column(
            Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClickLabel = "Άνοιγμα") { vm.tapUnlessDragging(entry, drag) }.padding(horizontal = 4.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            T(note.text, weight = FontWeight.Medium, color = if (entry.done) C.Done else C.Ink, struck = entry.done, lines = 4)
            T(categories.nameOf(entry.categoryId), size = 13.sp, color = C.Soft, lines = 1)
        }
        if (note.time != null) T(note.time.label(), Modifier.padding(start = 8.dp), size = 15.sp, weight = FontWeight.SemiBold, color = C.Blue)
    }
}

@Composable
private fun NoteCard(vm: NotesViewModel, entry: Entry, categories: List<Category>, drag: DragToMerge) = Column(
    Modifier.card(vm, entry, drag).fillMaxWidth().clip(RoundedCornerShape(20.dp))
        .background(if (drag.over == entry.key) C.TintOver else C.Tint)
        .clickable(role = Role.Button, onClickLabel = "Άνοιγμα") { vm.tapUnlessDragging(entry, drag) }
        .padding(horizontal = 18.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
) {
    T(entry.notes.first().text, lines = 3)
    T(listOf(entry.times.label(), categories.nameOf(entry.categoryId)).filter { it.isNotEmpty() }.joinToString(", "), size = 13.sp, color = C.NoteSoft)
}

@Composable
private fun MergedCard(vm: NotesViewModel, entry: Entry, categories: List<Category>, drag: DragToMerge) {
    val group = entry.group ?: return
    Column(
        Modifier.card(vm, entry, drag).fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(if (drag.over == entry.key) C.RowOver else C.Card)
            .clickable(enabled = vm.picking != null) { vm.tap(entry) }
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (entry.kind == Kind.TODO) Tick(entry.done, "Όλες μαζί", { vm.toggle(entry) }, Modifier.offset(x = (-10).dp))
            Column(Modifier.weight(1f)) {
                T(
                    "${categories.nameOf(entry.categoryId)}, ${entry.notes.size} μαζί", size = 17.sp, weight = FontWeight.SemiBold,
                    color = if (entry.done) C.Done else C.Ink, struck = entry.done,
                )
                if (entry.times.isNotEmpty()) T(entry.times.label(), size = 15.sp, weight = FontWeight.SemiBold, color = C.Blue)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in entry.notes) SpokenNote(n, vm.today, lines = 2)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton("Χώρισέ τες", { if (drag.key == null) vm.split(group.id) }, Modifier.offset(x = (-8).dp), ink = C.Soft, weight = FontWeight.Medium)
            TextButton("Άνοιγμα", { vm.tapUnlessDragging(entry, drag) }, Modifier.offset(x = 8.dp))
        }
    }
}

/** A note inside a merged card, exactly as it was said. */
@Composable
fun SpokenNote(note: Note, today: LocalDate, lines: Int = Int.MAX_VALUE) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(C.Ground).padding(horizontal = 12.dp, vertical = 10.dp),
) {
    val said = spokenAt(note.createdAt, today, ZoneId.systemDefault())
    T(if (note.time == null) said else "$said, για τις ${note.time.label()}", size = 13.sp, color = C.Soft)
    T(note.text, size = 15.sp, lines = lines)
}

@Composable
fun WeekScreen(vm: NotesViewModel, entries: List<Entry>) {
    val week = weekOf(vm.week)
    val byDay = remember(entries) { entries.groupBy { it.date } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 20.dp, end = 12.dp, top = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                T(weekLabel(week), size = 14.sp, color = C.Soft)
                Title("Εβδομάδα")
            }
            TextButton("Πριν", { vm.moveWeek(-1) }, Modifier.semantics { contentDescription = "Προηγούμενη εβδομάδα" })
            TextButton("Μετά", { vm.moveWeek(1) }, Modifier.semantics { contentDescription = "Επόμενη εβδομάδα" })
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { for (d in week) WeekDay(vm, d, byDay[d].orEmpty()) }
    }
}

@Composable
private fun WeekDay(vm: NotesViewModel, day: LocalDate, entries: List<Entry>) {
    val today = day == vm.today
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (today) C.Tint else C.Card)
            .clickable(role = Role.Button, onClickLabel = "Άνοιγμα") { vm.open(day) }.padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            Modifier.width(44.dp).clearAndSetSemantics { contentDescription = "${day.fullName()} ${day.dayOfMonth}" },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val ink = if (today) C.Blue else C.Ink
            T(day.shortName(), size = 13.sp, color = ink)
            T("${day.dayOfMonth}", size = 22.sp, weight = FontWeight.Bold, color = ink)
        }
        Column(Modifier.weight(1f).heightIn(min = 48.dp), verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)) {
            for (e in entries) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                T(e.title(), Modifier.weight(1f), size = 15.sp, lines = 1, color = if (e.done) C.Done else C.Ink, struck = e.done)
                if (e.time != null) T(e.time!!.label(), size = 15.sp, weight = FontWeight.SemiBold, color = C.Blue)
            }
            if (entries.isEmpty()) T("Ελεύθερη", size = 15.sp, color = C.Soft)
        }
    }
}

@Composable
fun AllScreen(vm: NotesViewModel, entries: List<Entry>, categories: List<Category>, drag: DragToMerge) {
    var query by rememberSaveable { mutableStateOf("") }
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }
    val filter = picked?.takeIf { id -> categories.any { it.id == id } }
    // The newest days first: this screen is for looking back.
    val found = remember(entries, query, filter) { search(entries, query, filter).groupBy { it.date }.toSortedMap(reverseOrder()).values.flatten() }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(top = 20.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Title("Όλα", Modifier.weight(1f))
                TextButton("Κατηγορίες", vm::openCategories)
                TextButton("Μοντέλα", vm::openModels)
            }
            Field(query, { query = it }, "Αναζήτηση", Modifier.padding(horizontal = 20.dp), placeholder = "Αναζήτηση")
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Choice("Όλα", filter == null, { picked = null }, radius = 24.dp, size = 15.sp, inset = 16.dp)
                for (c in categories) Choice(c.name, filter == c.id, { picked = c.id }, radius = 24.dp, size = 15.sp, inset = 16.dp)
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(found, key = { it.key }) { e ->
                val note = e.kind == Kind.NOTE
                Column(
                    Modifier.card(vm, e, drag).fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .background(if (drag.over == e.key) C.TintOver else if (note) C.Tint else C.Card)
                        .clickable(role = Role.Button, onClickLabel = "Άνοιγμα") { vm.tapUnlessDragging(e, drag) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    T(e.title(), weight = FontWeight.Medium, color = if (e.done) C.Done else C.Ink, struck = e.done, lines = 3)
                    val about = listOf(e.date.longLabel(), e.times.label(), categories.nameOf(e.categoryId), if (e.merged) "${e.notes.size} σημειώσεις μαζί" else "")
                    T(about.filter { it.isNotEmpty() }.joinToString(", "), size = 13.sp, color = C.NoteSoft)
                }
            }
            if (found.isEmpty()) item {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { T("Δεν βρέθηκε κάτι.", color = C.Soft) }
            }
        }
    }
}
