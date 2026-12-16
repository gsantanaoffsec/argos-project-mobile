package br.com.argos.audit

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.argos.audit.domain.Level

private val dm = FontFamily(Font(R.font.dm_regular), Font(R.font.dm_medium, FontWeight.Medium),
    Font(R.font.dm_bold, FontWeight.Bold))
private val type = Typography(
    headlineLarge = TextStyle(fontFamily = dm, fontSize = 34.sp, lineHeight = 39.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
    titleLarge = TextStyle(fontFamily = dm, fontSize = 25.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontFamily = dm, fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
    bodyLarge = TextStyle(fontFamily = dm, fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = dm, fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = dm, fontSize = 14.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontFamily = dm, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold),
    labelMedium = TextStyle(fontFamily = dm, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun ArgosTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ink = if (dark) Color.White else Color(0xFF111111)
    val paper = if (dark) Color(0xFF101010) else Color.White
    val panel = if (dark) Color(0xFF202020) else Color(0xFFF4F4F4)
    val muted = if (dark) Color(0xFFBDBDBD) else Color(0xFF545454)
    val colors = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        background = paper, surface = paper, surfaceTint = paper, surfaceContainer = paper,
        surfaceContainerLow = panel, surfaceContainerHigh = panel, surfaceVariant = panel,
        onSurface = ink, onBackground = ink, onSurfaceVariant = muted, outline = muted,
        primary = ink, onPrimary = paper, secondary = ink, secondaryContainer = ink,
        onSecondaryContainer = paper, primaryContainer = panel, onPrimaryContainer = ink,
        error = ink, inverseSurface = ink, inverseOnSurface = paper,
    )
    MaterialTheme(colorScheme = colors, typography = type,
        shapes = Shapes(medium = RoundedCornerShape(20.dp), extraLarge = RoundedCornerShape(28.dp)), content = content)
}

@Composable
fun RiskLabel(level: Level) {
    val dark = isSystemInDarkTheme()
    val (title, color) = when (level) {
        Level.LOW -> "○  Baixo" to if (dark) Color(0xFFB9C5D4) else Color(0xFF475569)
        Level.MEDIUM -> "◇  Médio" to if (dark) Color(0xFFF5CD72) else Color(0xFF855400)
        Level.HIGH -> "△  Alto" to if (dark) Color(0xFFFFA875) else Color(0xFFA13B00)
        Level.CRITICAL -> "!  Crítico" to if (dark) Color(0xFFFF999F) else Color(0xFFAE202A)
    }
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
        Text(title, Modifier.padding(horizontal = 12.dp, vertical = 5.dp), color = color,
            style = type.bodySmall, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Caption(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = type.bodySmall)
}

@Composable
fun ScoreLine(points: Int, description: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("+$points", style = type.titleMedium)
        Text(description, Modifier.weight(1f))
    }
}
