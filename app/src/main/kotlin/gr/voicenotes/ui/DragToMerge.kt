package gr.voicenotes.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** Which card is being carried, and which one is under it. */
class DragToMerge {
    var key by mutableStateOf<String?>(null); private set
    var over by mutableStateOf<String?>(null); private set
    var text by mutableStateOf(""); private set
    var position by mutableStateOf(Offset.Zero); private set
    private val cards = mutableMapOf<String, Rect>()

    fun place(key: String, bounds: Rect) { cards[key] = bounds }
    fun remove(key: String) { cards.remove(key) }

    fun start(key: String, text: String, at: Offset) {
        this.key = key
        this.text = text
        position = at
        over = null
    }

    fun move(to: Offset) {
        position = to
        over = cards.entries.firstOrNull { (k, bounds) -> k != key && bounds.contains(to) }?.key
    }

    /** Returns the carried card and the one that it was dropped on. */
    fun drop(): Pair<String, String>? {
        val from = key
        val to = over
        cancel()
        return if (from != null && to != null) from to to else null
    }

    fun cancel() {
        key = null
        over = null
    }
}

/** Hold a card and drag it onto another one to merge them. */
@Composable
fun Modifier.mergeable(key: String, text: String, drag: DragToMerge, enabled: Boolean, onMerge: (String, String) -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    val currentText by rememberUpdatedState(text)
    val currentMerge by rememberUpdatedState(onMerge)
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(key) { onDispose { drag.remove(key) } }
    return this
        .onGloballyPositioned {
            place[0] = it
            drag.place(key, it.boundsInRoot())
        }
        .pointerInput(key, enabled) {
            if (!enabled) return@pointerInput
            fun toRoot(local: Offset) = place[0]?.takeIf { it.isAttached }?.localToRoot(local) ?: local
            detectDragGesturesAfterLongPress(
                onDragStart = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    drag.start(key, currentText, toRoot(it))
                },
                onDrag = { change, _ ->
                    change.consume()
                    drag.move(toRoot(change.position))
                },
                onDragEnd = { drag.drop()?.let { (from, to) -> currentMerge(from, to) } },
                onDragCancel = { drag.cancel() },
            )
        }
}

/** The card under the finger. */
@Composable
fun DraggedCard(drag: DragToMerge) {
    if (drag.key == null) return
    val screen = LocalConfiguration.current.screenWidthDp.dp
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .offset {
                val width = 300.dp.toPx()
                val margin = 8.dp.toPx()
                val right = (screen.toPx() - width - margin).coerceAtLeast(margin)
                IntOffset((drag.position.x - width / 2).coerceIn(margin, right).roundToInt(), (drag.position.y - 104.dp.toPx()).roundToInt())
            }
            .width(300.dp)
            .shadow(14.dp, shape)
            .background(Color.White, shape)
            .border(2.dp, C.Blue, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        T(drag.text, weight = FontWeight.Medium, lines = 2)
        T(if (drag.over != null) "Άφησέ την για ένωση" else "Σύρε την πάνω σε άλλη", size = 13.sp, weight = FontWeight.SemiBold, color = C.Blue)
    }
}
