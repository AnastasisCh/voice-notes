package gr.voicenotes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import gr.voicenotes.NotesViewModel
import gr.voicenotes.Overlay
import gr.voicenotes.R
import gr.voicenotes.Tab

@Composable
fun NotesUi(vm: NotesViewModel, onRecord: () -> Unit, onTimeSet: () -> Unit) {
    val entries by vm.entries.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val drag = remember { DragToMerge() }
    val overlay = vm.overlay
    val covered = overlay != null || vm.form != null
    val all = entries.orEmpty()

    BackHandler(enabled = !covered && (vm.picking != null || vm.tab != Tab.DAY || vm.day != vm.today)) {
        if (vm.picking != null) vm.stopPicking() else vm.open(Tab.DAY)
    }

    Box(Modifier.fillMaxSize().background(C.Ground)) {
        // While something covers the screen, a screen reader must not reach what is behind it.
        Column(if (covered) Modifier.fillMaxSize().clearAndSetSemantics { } else Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).statusBarsPadding()) {
                if (entries != null) when (vm.tab) {
                    Tab.DAY -> DayScreen(vm, all, categories, drag)
                    Tab.WEEK -> WeekScreen(vm, all)
                    Tab.ALL -> AllScreen(vm, all, categories, drag)
                }
                Column(Modifier.align(Alignment.BottomCenter).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (vm.deleted != null) Banner("Η σημείωση διαγράφηκε", "Αναίρεση", vm::undoDelete)
                    if (vm.picking != null) Banner("Πάτα τη σημείωση που ταιριάζει", "Ακύρωση", vm::stopPicking)
                }
            }
            BottomBar(vm.tab, vm::open, onRecord)
        }
        DraggedCard(drag)

        when (overlay) {
            null -> Unit
            is Overlay.Recording -> RecordingScreen(vm, overlay.startedAt, overlay.offline)
            Overlay.Transcribing -> TranscribingScreen()
            Overlay.Review -> ReviewScreen(vm, categories, onTimeSet)
            is Overlay.Edit -> EditSheet(vm, overlay.note, categories, onTimeSet)
            is Overlay.Merged -> all.firstOrNull { it.group?.id == overlay.groupId }?.let { MergedSheet(vm, it) }
            Overlay.Categories -> CategoriesSheet(vm, categories)
            Overlay.Models -> ModelsScreen(vm)
        }
        vm.form?.let { CategoryFormScreen(vm, it) }
    }
}

@Composable
private fun Banner(text: String, action: String, onAction: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(C.Ink).padding(start = 18.dp, top = 6.dp, bottom = 6.dp, end = 8.dp)
        .semantics { liveRegion = LiveRegionMode.Polite },
    verticalAlignment = Alignment.CenterVertically,
) {
    T(text, Modifier.weight(1f), size = 15.sp, color = Color.White)
    TextButton(action, onAction, ink = C.NightSoft)
}

@Composable
private fun BottomBar(tab: Tab, onTab: (Tab) -> Unit, onRecord: () -> Unit) = Row(
    Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding().height(84.dp).padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    @Composable
    fun item(label: String, target: Tab, modifier: Modifier) = Box(
        modifier.height(56.dp).clip(RoundedCornerShape(14.dp)).selectable(tab == target, role = Role.Tab) { onTab(target) },
        contentAlignment = Alignment.Center,
    ) { T(label, size = 14.sp, weight = FontWeight.SemiBold, color = if (tab == target) C.Blue else C.Soft, lines = 1) }

    item("Σήμερα", Tab.DAY, Modifier.weight(1f))
    item("Εβδομάδα", Tab.WEEK, Modifier.weight(1f))
    Box(
        Modifier.padding(horizontal = 8.dp).size(68.dp).clip(CircleShape).background(C.Blue).clickable(role = Role.Button, onClick = onRecord),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(R.drawable.ic_mic), "Νέα ηχογράφηση", tint = Color.White) }
    item("Όλα", Tab.ALL, Modifier.weight(1f))
}

@Composable
fun CpuNotice() = Column(
    Modifier.fillMaxSize().background(C.Ground).padding(32.dp), verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
) {
    Title("Χρειάζεσαι την άλλη έκδοση", size = 28.sp)
    T("Ο επεξεργαστής αυτού του κινητού είναι παλιότερος. Κατέβασε το αρχείο που τελειώνει σε «compat» από την ίδια σελίδα στο GitHub.", align = TextAlign.Start)
}
