package gr.voicenotes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import gr.voicenotes.CategoryStep
import gr.voicenotes.NotesViewModel
import gr.voicenotes.domain.Category
import gr.voicenotes.domain.Kind
import gr.voicenotes.domain.dayTitle
import gr.voicenotes.domain.label
import kotlinx.coroutines.delay
import kotlin.math.sqrt

/** Covers the whole screen, and keeps touches from reaching what is behind it. */
@Composable
fun Cover(title: String, fill: Color = C.Ground, content: @Composable () -> Unit) = Box(
    Modifier.fillMaxSize().background(fill).pointerInput(Unit) { }.semantics { paneTitle = title }.systemBarsPadding().imePadding(),
) { content() }

private const val BARS = 24

@Composable
fun RecordingScreen(vm: NotesViewModel, startedAt: Long, offline: Boolean) {
    BackHandler(onBack = vm::cancelRecording)
    var seconds by remember { mutableLongStateOf(0L) }
    val levels = remember { mutableStateListOf<Float>().apply { repeat(BARS) { add(0f) } } }
    LaunchedEffect(startedAt) {
        while (true) {
            seconds = (System.currentTimeMillis() - startedAt) / 1000
            levels.removeAt(0)
            levels.add(vm.level.value)
            delay(100)
        }
    }
    Cover("Ηχογράφηση", C.Night) {
        Column(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, top = 32.dp, bottom = 24.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                T("Σε ακούω", size = 17.sp, color = C.NightSoft)
                Text(
                    "%d:%02d".format(seconds / 60, seconds % 60), color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.03).em, lineHeight = 1.1.em,
                )
                Text(
                    buildAnnotatedString {
                        append("Μπαίνει στη μέρα: ")
                        withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.SemiBold)) { append(dayTitle(vm.target(), vm.today)) }
                    },
                    Modifier.padding(top = 12.dp), color = C.NightSoft,
                )
                if (offline) Column(
                    Modifier.padding(top = 20.dp).fillMaxWidth().background(Color.White, RoundedCornerShape(18.dp)).padding(16.dp)
                        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    T("Είσαι εκτός σύνδεσης", weight = FontWeight.SemiBold)
                    T("Θα γράψει το μικρό μοντέλο του κινητού. Μπορεί να κάνει περισσότερα λάθη.", size = 15.sp, color = C.Soft)
                }
            }
            Row(
                Modifier.fillMaxWidth().height(140.dp).clearAndSetSemantics { },
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            ) {
                // The square root makes a quiet voice visible too.
                for (l in levels) Box(Modifier.width(6.dp).height((8 + 132 * sqrt(l.coerceIn(0f, 1f))).dp).background(Color.White, RoundedCornerShape(3.dp)))
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Pill("Τέλος", vm::finishRecording, Modifier.fillMaxWidth(), fill = Color.White, ink = C.Night, height = 60.dp)
                Pill("Ακύρωση", vm::cancelRecording, Modifier.fillMaxWidth(), fill = Color.Transparent, ink = Color.White, height = 48.dp)
            }
        }
    }
}

@Composable
fun TranscribingScreen() {
    BackHandler { }
    Cover("Γράφω αυτό που είπες", C.Night) {
        Column(
            Modifier.fillMaxSize().semantics { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            CircularProgressIndicator(color = Color.White)
            T("Γράφω αυτό που είπες…", size = 17.sp, color = C.NightSoft)
        }
    }
}

private enum class Picker { TIME, CATEGORY }

@Composable
fun ReviewScreen(vm: NotesViewModel, categories: List<Category>, onTimeSet: () -> Unit) {
    val draft = vm.draft ?: return
    var picker by rememberSaveable { mutableStateOf<Picker?>(null) }
    // Going back must not throw away something that was just said: that takes a button.
    BackHandler { }
    Cover("Έλεγχος") {
        Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Title(if (draft.notice != null || draft.text.isEmpty()) "Νέα σημείωση" else "Αυτό κατάλαβα", size = 28.sp)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                if (draft.notice != null) T(draft.notice, color = C.Danger)
                if (draft.info != null) T(draft.info, size = 15.sp, color = C.Soft)
                if (vm.unwritten != null && draft.text.isEmpty()) {
                    Pill("Δοκίμασε ξανά", vm::retry, Modifier.fillMaxWidth(), fill = C.Tint, ink = C.BlueInk, height = 48.dp)
                }
                Field(
                    draft.text, { text -> vm.edit { it.copy(text = text) } }, "Κείμενο σημείωσης",
                    placeholder = "Τι θέλεις να θυμάσαι;", minLines = 4, maxLines = 10, size = 18.sp,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    T("Είδος", size = 14.sp, weight = FontWeight.SemiBold)
                    KindChoice(draft.kind) { kind -> vm.edit { it.copy(kind = kind, whyKind = null) } }
                    if (draft.whyKind != null) T("Επειδή είπες «${draft.whyKind}»", size = 14.sp, color = C.Soft)
                }
                Dropdown(
                    "Ώρα", draft.time?.label() ?: "Χωρίς ώρα", { picker = Picker.TIME }, Color.White,
                    why = draft.whyTime?.let { "Επειδή είπες «$it»" },
                )
                val why = when (draft.categoryStep) {
                    CategoryStep.LOOKING -> "Ψάχνω την κατηγορία…"
                    CategoryStep.CHOSEN -> "Τη διάλεξα από το νόημα"
                    CategoryStep.UNSURE -> "Δεν είμαι σίγουρος, διάλεξε εσύ"
                    CategoryStep.NO_MODEL -> "Για αυτόματη επιλογή, κατέβασε το μοντέλο κατηγοριών"
                    CategoryStep.BY_PERSON -> null
                }
                Dropdown("Κατηγορία", categories.nameOf(draft.categoryId), { picker = Picker.CATEGORY }, Color.White, why = why)
                if (vm.showScores && draft.scores.isNotEmpty()) {
                    T(draft.scores.joinToString("   ") { (name, score) -> "$name $score" }, size = 14.sp, color = C.Soft)
                }
            }
            Column {
                Pill("Αποθήκευση", { if (draft.time != null) onTimeSet(); vm.save() }, Modifier.fillMaxWidth(), height = 58.dp, enabled = draft.text.isNotBlank())
                Pill("Απόρριψη", vm::discard, Modifier.fillMaxWidth(), fill = Color.Transparent, ink = C.Ink, height = 48.dp)
            }
        }
    }
    val setCategory = { id: Long? -> vm.edit { it.copy(categoryId = id, categoryStep = CategoryStep.BY_PERSON) } }
    when (picker) {
        null -> Unit
        Picker.TIME -> TimeSheet(draft.time, { picker = null }) { time -> vm.edit { it.copy(time = time, whyTime = null) }; picker = null }
        Picker.CATEGORY -> CategorySheet(
            categories, draft.categoryId, { picker = null },
            onNew = { picker = null; vm.openForm(null) { id -> setCategory(id) } },
        ) { setCategory(it); picker = null }
    }
}

@Composable
fun KindChoice(kind: Kind, onChange: (Kind) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Choice("Να κάνω", kind == Kind.TODO, { onChange(Kind.TODO) }, Modifier.weight(1f))
    Choice("Σημείωση", kind == Kind.NOTE, { onChange(Kind.NOTE) }, Modifier.weight(1f))
}
