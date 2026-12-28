package gr.voicenotes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import gr.voicenotes.CategoryForm
import gr.voicenotes.NotesViewModel
import gr.voicenotes.Tab
import gr.voicenotes.domain.Category
import gr.voicenotes.domain.Entry
import gr.voicenotes.domain.Kind
import gr.voicenotes.domain.Note
import gr.voicenotes.domain.label
import gr.voicenotes.domain.longLabel
import gr.voicenotes.domain.shortName
import gr.voicenotes.domain.weekOf
import gr.voicenotes.ml.Model
import gr.voicenotes.ml.ModelState
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

private enum class EditPicker { TIME, CATEGORY, DATE }

/** Closing the sheet keeps the changes, whichever way it is closed. */
@Composable
fun EditSheet(vm: NotesViewModel, original: Note, categories: List<Category>, onTimeSet: () -> Unit) {
    var note by remember(original.id) { mutableStateOf(original) }
    var picker by remember { mutableStateOf<EditPicker?>(null) }
    val result = { if (note.text.isBlank()) note.copy(text = original.text) else note.copy(text = note.text.trim()) }
    val finish = {
        if (note.time != null && note.time != original.time) onTimeSet()
        if (result() == original) vm.close() else vm.update(result())
    }
    BackHandler(onBack = finish)
    Sheet("Επεξεργασία", finish) {
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Field(note.text, { note = note.copy(text = it) }, "Κείμενο", minLines = 3, maxLines = 8, fill = C.Ground, size = 17.sp)
            KindChoice(note.kind) { note = note.copy(kind = it, done = note.done && it == Kind.TODO) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(note.date.longLabel(), Modifier.weight(1f), size = 14.sp, weight = FontWeight.SemiBold)
                    TextButton("Άλλη μέρα", { picker = EditPicker.DATE })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (d in weekOf(note.date)) Choice(
                        d.shortName(), d == note.date, { note = note.copy(date = d) },
                        Modifier.weight(1f).semantics { contentDescription = d.longLabel() }, radius = 12.dp, size = 14.sp, inset = 0.dp,
                    )
                }
            }
            val reminder = note.time?.let {
                if (vm.remindersEnabled()) "Θα σου έρθει ειδοποίηση στις ${it.label()}." else "Οι ειδοποιήσεις είναι κλειστές για την εφαρμογή."
            }
            Dropdown("Ώρα", note.time?.label() ?: "Χωρίς ώρα", { picker = EditPicker.TIME }, C.Ground, why = reminder)
            Dropdown("Κατηγορία", categories.nameOf(note.categoryId), { picker = EditPicker.CATEGORY }, C.Ground)
            Pill("Ένωση με άλλη σημείωση", { vm.startPicking(result()) }, Modifier.fillMaxWidth(), fill = C.Tint, ink = C.BlueInk, height = 48.dp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Διαγραφή", { vm.delete(original) }, Modifier.weight(1f), fill = C.DangerTint, ink = C.Danger)
            Pill("Έτοιμο", finish, Modifier.weight(2f))
        }
    }
    when (picker) {
        null -> Unit
        EditPicker.TIME -> TimeSheet(note.time, { picker = null }) { note = note.copy(time = it); picker = null }
        EditPicker.DATE -> DateDialog(note.date, { picker = null }) { note = note.copy(date = it); picker = null }
        EditPicker.CATEGORY -> CategorySheet(
            categories, note.categoryId, { picker = null },
            onNew = { picker = null; vm.openForm(null) { id -> note = note.copy(categoryId = id) } },
        ) { note = note.copy(categoryId = it); picker = null }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(date: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton("Εντάξει", {
                val picked = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                if (picked != null) onPick(picked) else onDismiss()
            })
        },
        dismissButton = { TextButton("Ακύρωση", onDismiss) },
    ) { DatePicker(state) }
}

@Composable
fun MergedSheet(vm: NotesViewModel, entry: Entry) {
    val group = entry.group ?: return
    BackHandler(onBack = vm::close)
    Sheet("Ενωμένες σημειώσεις", vm::close) {
        Title("${entry.notes.size} σημειώσεις μαζί", size = 20.sp)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (n in entry.notes) SpokenNote(n, vm.today)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // The card on the day screen has this button on it already.
            if (vm.tab == Tab.ALL) Pill("Χώρισέ τες", { vm.split(group.id) }, Modifier.weight(1f), fill = C.Chip, ink = C.Ink)
            Pill("Έτοιμο", vm::close, Modifier.weight(1f))
        }
    }
}

@Composable
fun TimeSheet(time: LocalTime?, onDismiss: () -> Unit, onPick: (LocalTime?) -> Unit) {
    var hour by remember { mutableIntStateOf(time?.hour ?: 12) }
    var minute by remember { mutableIntStateOf(time?.minute ?: 0) }
    BackHandler(onBack = onDismiss)
    Sheet("Ώρα", onDismiss) {
        SheetHeader("Ώρα", onDismiss)
        Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 40.dp).height(48.dp).background(C.Tint, RoundedCornerShape(14.dp)))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Wheel(24, hour, "Ώρα") { hour = it }
                T(":", size = 28.sp, weight = FontWeight.Bold)
                Wheel(60, minute, "Λεπτά") { minute = it }
            }
        }
        val picked = LocalTime.of(hour, minute)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Χωρίς ώρα", { onPick(null) }, Modifier.weight(1f), fill = C.Chip, ink = C.Ink)
            Pill("Βάλε ${picked.label()}", { onPick(picked) }, Modifier.weight(1f))
        }
    }
}

/** Five rows of 48 dp, with the chosen one in the middle. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Wheel(count: Int, start: Int, label: String, onChange: (Int) -> Unit) {
    val state = rememberLazyListState(start)
    val scope = rememberCoroutineScope()
    val half = with(LocalDensity.current) { 24.dp.toPx() }
    val chosen by remember {
        derivedStateOf { (state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > half) 1 else 0).coerceIn(0, count - 1) }
    }
    LaunchedEffect(chosen) { onChange(chosen) }
    LazyColumn(
        Modifier.size(96.dp, 240.dp).semantics { contentDescription = label },
        state = state, contentPadding = PaddingValues(vertical = 96.dp), flingBehavior = rememberSnapFlingBehavior(state),
    ) {
        items(count) { i ->
            val on = i == chosen
            Box(
                Modifier.fillMaxWidth().height(48.dp).clickable { scope.launch { state.animateScrollToItem(i) } },
                contentAlignment = Alignment.Center,
            ) { T("%02d".format(i), size = if (on) 28.sp else 21.sp, weight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) C.BlueInk else C.Soft) }
        }
    }
}

@Composable
private fun CategoryRow(name: String, about: String, on: Boolean, onClick: () -> Unit) = Column(
    Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).background(if (on) C.Blue else C.Chip)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
    verticalArrangement = Arrangement.Center,
) {
    T(name, weight = FontWeight.SemiBold, color = if (on) Color.White else C.Ink)
    if (about.isNotEmpty()) T(about, size = 14.sp, color = if (on) Color.White else C.NoteSoft, lines = 2)
}

@Composable
fun CategorySheet(categories: List<Category>, current: Long?, onDismiss: () -> Unit, onNew: () -> Unit, onPick: (Long?) -> Unit) {
    BackHandler(onBack = onDismiss)
    Sheet("Κατηγορία", onDismiss) {
        SheetHeader("Κατηγορία", onDismiss)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CategoryRow(NO_CATEGORY, "", current == null) { onPick(null) }
            for (c in categories) CategoryRow(c.name, "", current == c.id) { onPick(c.id) }
        }
        Pill("Νέα κατηγορία", onNew, Modifier.fillMaxWidth(), fill = C.Tint, ink = C.BlueInk, height = 52.dp)
    }
}

@Composable
fun CategoriesSheet(vm: NotesViewModel, categories: List<Category>) {
    BackHandler(onBack = vm::close)
    Sheet("Οι κατηγορίες σου", vm::close) {
        SheetHeader("Οι κατηγορίες σου", vm::close)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (c in categories) CategoryRow(c.name, c.description, false) { vm.openForm(c) }
        }
        Pill("Νέα κατηγορία", { vm.openForm(null) }, Modifier.fillMaxWidth(), fill = C.Tint, ink = C.BlueInk, height = 52.dp)
    }
}

@Composable
fun CategoryFormScreen(vm: NotesViewModel, form: CategoryForm) {
    var name by rememberSaveable { mutableStateOf(form.category?.name.orEmpty()) }
    var about by rememberSaveable { mutableStateOf(form.category?.description.orEmpty()) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }
    BackHandler(onBack = vm::closeForm)
    Cover("Κατηγορία") {
        Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Title(if (form.category == null) "Νέα κατηγορία" else "Κατηγορία", size = 28.sp)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    T("Όνομα", size = 14.sp, weight = FontWeight.SemiBold)
                    Field(name, { name = it; error = null }, "Όνομα", placeholder = "π.χ. Πειραιώς")
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    T("Τι μπαίνει εδώ (προαιρετικά)", size = 14.sp, weight = FontWeight.SemiBold)
                    Field(about, { about = it }, "Τι μπαίνει εδώ", placeholder = "π.χ. Azure, Key Vault, migration στην τράπεζα", minLines = 3, maxLines = 6)
                    T("Βοηθάει όταν το όνομα δεν λέει πολλά. Οι αγγλικοί όροι που γράφεις εδώ γράφονται πιο σωστά και από τη φωνή σου.", size = 14.sp, color = C.Soft)
                }
            }
            Column {
                error?.let { T(it, Modifier.padding(bottom = 8.dp), size = 14.sp, color = C.Danger) }
                Pill("Αποθήκευση", { error = vm.saveCategory(name, about) }, Modifier.fillMaxWidth(), height = 58.dp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally)) {
                    TextButton("Ακύρωση", vm::closeForm, ink = C.Ink)
                    if (form.category != null) TextButton("Διαγραφή", { confirm = true }, ink = C.Danger)
                }
            }
        }
    }
    if (confirm && form.category != null) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { T("Διαγραφή «${form.category.name}»;", size = 20.sp, weight = FontWeight.Bold) },
        text = { T("Οι σημειώσεις της μένουν, χωρίς κατηγορία.") },
        confirmButton = { TextButton("Διαγραφή", { confirm = false; vm.deleteCategory(form.category) }, ink = C.Danger) },
        dismissButton = { TextButton("Ακύρωση", { confirm = false }) },
    )
}

@Composable
fun ModelsScreen(vm: NotesViewModel) {
    val states by vm.models.collectAsStateWithLifecycle()
    BackHandler(onBack = vm::close)
    Cover("Μοντέλα") {
        Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Title("Μοντέλα", size = 28.sp)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                T("Κατεβαίνουν μία φορά, με Wi-Fi, και δουλεύουν χωρίς ίντερνετ. Όταν έχεις ίντερνετ, τη φωνή τη γράφει ένα μεγαλύτερο μοντέλο στο Cloudflare.", color = C.Soft)
                ModelCard(vm, Model.WHISPER_SMALL, states, "Φωνή χωρίς ίντερνετ, καλύτερη ακρίβεια", "Γράφει αυτό που λες όταν είσαι εκτός σύνδεσης. Φτάνει ένα από τα δύο μοντέλα φωνής.")
                ModelCard(vm, Model.WHISPER_BASE, states, "Φωνή χωρίς ίντερνετ, πιο γρήγορη", "Για πιο αργό κινητό. Κάνει περισσότερα λάθη στα ελληνικά. Αν υπάρχουν και τα δύο, χρησιμοποιείται το πρώτο.")
                ModelCard(vm, Model.EMBEDDINGS, states, "Κατηγορίες", "Διαλέγει κατηγορία από το νόημα. Χωρίς αυτό τη διαλέγεις εσύ.")
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        T("Δείξε τα σκορ των κατηγοριών", weight = FontWeight.SemiBold)
                        T("Για δοκιμές: πόσο ταιριάζει κάθε σημείωση, από 0 έως 100.", size = 14.sp, color = C.Soft)
                    }
                    Switch(vm.showScores, vm::changeShowScores, Modifier.semantics { contentDescription = "Δείξε τα σκορ των κατηγοριών" })
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Pill("Κλείσιμο", vm::close, Modifier.fillMaxWidth(), height = 58.dp)
                Pill("Γράψε μια σημείωση χωρίς φωνή", vm::write, Modifier.fillMaxWidth(), fill = Color.Transparent, ink = C.Blue, height = 48.dp)
            }
        }
    }
}

@Composable
private fun ModelCard(vm: NotesViewModel, model: Model, states: Map<Model, ModelState>, title: String, about: String) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    T(title, size = 17.sp, weight = FontWeight.SemiBold)
    T(about, size = 14.sp, color = C.Soft)
    when (val state = states[model] ?: ModelState.Missing) {
        ModelState.Missing -> Pill("Κατέβασε ${model.megabytes} MB", { vm.download(model) }, Modifier.fillMaxWidth(), fill = C.Tint, ink = C.BlueInk, height = 48.dp)
        is ModelState.Failed -> {
            T(state.reason, size = 14.sp, color = C.Danger)
            Pill("Δοκίμασε ξανά", { vm.download(model) }, Modifier.fillMaxWidth(), fill = C.Tint, ink = C.BlueInk, height = 48.dp)
        }
        is ModelState.Downloading -> {
            LinearProgressIndicator(progress = { state.progress }, Modifier.fillMaxWidth(), color = C.Blue, trackColor = C.Chip)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val doing = if (state.waitingForWifi) "Περιμένει Wi-Fi" else "Κατεβαίνει, ${(state.progress * 100).toInt()}%"
                T(doing, Modifier.weight(1f), size = 14.sp, weight = FontWeight.SemiBold)
                TextButton("Ακύρωση", { vm.deleteModel(model) })
            }
        }
        ModelState.Ready -> Row(verticalAlignment = Alignment.CenterVertically) {
            T("Έτοιμο", Modifier.weight(1f), weight = FontWeight.SemiBold, color = C.Blue)
            TextButton("Σβήσιμο", { vm.deleteModel(model) }, ink = C.Soft)
        }
    }
}
