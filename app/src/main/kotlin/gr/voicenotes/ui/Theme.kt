package gr.voicenotes.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import gr.voicenotes.R

object C {
    val Ground = Color(0xFFF3F5FA)
    val Card = Color.White
    val Ink = Color(0xFF10182B)
    val Soft = Color(0xFF56607A)
    val NoteSoft = Color(0xFF434E70)
    val Done = Color(0xFF5C667F)
    val Ring = Color(0xFF7B86A3)
    val Blue = Color(0xFF2447D6)
    val BlueInk = Color(0xFF1C3AB4)
    val Tint = Color(0xFFDFE6FF)
    val TintOver = Color(0xFFB4C4FF)
    val RowOver = Color(0xFFC9D5FF)
    val Chip = Color(0xFFE6EAF4)
    val Night = Color(0xFF142A8C)
    val NightSoft = Color(0xFFCBD6FF)
    val Danger = Color(0xFF9B1C12)
    val DangerTint = Color(0xFFFBE6E4)
    val Scrim = Color(0x8010182B)
}

val Commissioner = FontFamily(
    Font(R.font.commissioner_regular, FontWeight.Normal),
    Font(R.font.commissioner_medium, FontWeight.Medium),
    Font(R.font.commissioner_semibold, FontWeight.SemiBold),
    Font(R.font.commissioner_bold, FontWeight.Bold),
)

val Body = TextStyle(fontFamily = Commissioner, fontSize = 16.sp, lineHeight = 1.4.em, color = C.Ink)

@Composable
fun NotesTheme(content: @Composable () -> Unit) {
    val base = Typography()
    val typography = Typography(
        headlineLarge = base.headlineLarge.copy(fontFamily = Commissioner),
        titleLarge = base.titleLarge.copy(fontFamily = Commissioner),
        titleSmall = base.titleSmall.copy(fontFamily = Commissioner),
        bodyLarge = base.bodyLarge.copy(fontFamily = Commissioner),
        bodyMedium = base.bodyMedium.copy(fontFamily = Commissioner),
        labelLarge = base.labelLarge.copy(fontFamily = Commissioner),
    )
    val colors = lightColorScheme(
        primary = C.Blue, onPrimary = Color.White, background = C.Ground, onBackground = C.Ink,
        surface = Color.White, onSurface = C.Ink, surfaceContainerHigh = Color.White, onSurfaceVariant = C.Soft,
    )
    MaterialTheme(colorScheme = colors, typography = typography) {
        CompositionLocalProvider(LocalTextStyle provides Body, content = content)
    }
}
