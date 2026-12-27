package gr.voicenotes.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

@Composable
fun T(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 16.sp,
    weight: FontWeight = FontWeight.Normal,
    color: Color = C.Ink,
    struck: Boolean = false,
    lines: Int = Int.MAX_VALUE,
    align: TextAlign? = null,
) = Text(
    text, modifier, color = color, fontSize = size, fontWeight = weight, maxLines = lines, overflow = TextOverflow.Ellipsis,
    textDecoration = if (struck) TextDecoration.LineThrough else null, textAlign = align,
)

@Composable
fun Title(text: String, modifier: Modifier = Modifier, size: TextUnit = 34.sp) = Text(
    text, modifier.semantics { heading() }, fontSize = size, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em, lineHeight = 1.15.em,
)

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) =
    T(text, modifier.semantics { heading() }, 17.sp, FontWeight.SemiBold)

/** The full-width button of the design. */
@Composable
fun Pill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fill: Color = C.Blue,
    ink: Color = Color.White,
    height: Dp = 54.dp,
    enabled: Boolean = true,
) = Box(
    modifier.height(height).clip(RoundedCornerShape(height / 2)).background(if (enabled) fill else C.Chip)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center,
) { T(text, weight = FontWeight.Bold, color = if (enabled) ink else C.Soft, align = TextAlign.Center) }

@Composable
fun TextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, ink: Color = C.Blue, weight: FontWeight = FontWeight.SemiBold) = Box(
    modifier.height(48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp),
    contentAlignment = Alignment.Center,
) { T(text, size = 15.sp, color = ink, weight = weight) }

/** One of several choices: a day, a kind, a filter. */
@Composable
fun Choice(text: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, radius: Dp = 14.dp, size: TextUnit = 16.sp, inset: Dp = 4.dp) = Box(
    modifier.height(48.dp).clip(RoundedCornerShape(radius)).background(if (on) C.Blue else C.Chip)
        .selectable(selected = on, role = Role.RadioButton, onClick = onClick).padding(horizontal = inset),
    contentAlignment = Alignment.Center,
) { T(text, size = size, weight = FontWeight.SemiBold, color = if (on) Color.White else C.Ink, lines = 1) }

@Composable
fun Tick(done: Boolean, label: String, onToggle: () -> Unit, modifier: Modifier = Modifier) = Box(
    modifier.size(48.dp).clip(RoundedCornerShape(24.dp))
        .toggleable(value = done, role = Role.Checkbox, onValueChange = { onToggle() })
        .semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(Modifier.size(24.dp).clip(shape).background(if (done) C.Blue else Color.White).border(2.dp, if (done) C.Blue else C.Ring, shape)) {
        if (done) Canvas(Modifier.fillMaxSize().padding(5.dp)) {
            val stroke = 2.4.dp.toPx()
            val turn = Offset(size.width * 0.38f, size.height * 0.85f)
            drawLine(Color.White, Offset(size.width * 0.05f, size.height * 0.52f), turn, stroke, StrokeCap.Round)
            drawLine(Color.White, turn, Offset(size.width * 0.95f, size.height * 0.15f), stroke, StrokeCap.Round)
        }
    }
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    minLines: Int = 1,
    maxLines: Int = minLines,
    fill: Color = Color.White,
    size: TextUnit = 16.sp,
) = BasicTextField(
    value, onChange,
    modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(fill).semantics { contentDescription = label },
    textStyle = Body.copy(fontSize = size),
    singleLine = maxLines == 1,
    minLines = minLines,
    maxLines = maxLines,
    cursorBrush = SolidColor(C.Blue),
    decorationBox = { inner ->
        Box(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            if (value.isEmpty() && placeholder.isNotEmpty()) T(placeholder, size = size, color = C.Soft)
            inner()
        }
    },
)

/** Shows the current value and opens a sheet to change it. */
@Composable
fun Dropdown(label: String, value: String, onClick: () -> Unit, fill: Color, why: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        T(label, size = 14.sp, weight = FontWeight.SemiBold)
        Row(
            Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(fill)
                .clickable(role = Role.DropdownList, onClickLabel = "Αλλαγή", onClick = onClick).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            T(value, Modifier.weight(1f), weight = FontWeight.Medium, lines = 1)
            Canvas(Modifier.size(14.dp, 8.dp)) {
                val low = Offset(size.width / 2, size.height)
                drawLine(C.Soft, Offset.Zero, low, 2.dp.toPx(), StrokeCap.Round)
                drawLine(C.Soft, low, Offset(size.width, 0f), 2.dp.toPx(), StrokeCap.Round)
            }
        }
        if (why != null) T(why, size = 14.sp, color = C.Soft)
    }
}

/** A sheet from the bottom, over a dimmed screen. Touching outside it calls [onDismiss]. */
@Composable
fun Sheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val quiet = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxSize().background(C.Scrim).clickable(quiet, null, onClickLabel = "Κλείσιμο", onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier.statusBarsPadding().padding(top = 24.dp).fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(Color.White)
                .clickable(quiet, null) { }
                .semantics { paneTitle = title }
                .imePadding().navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}

@Composable
fun SheetHeader(title: String, onClose: () -> Unit) = Row(
    Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
) {
    Title(title, Modifier.weight(1f), 20.sp)
    TextButton("Κλείσιμο", onClose)
}
