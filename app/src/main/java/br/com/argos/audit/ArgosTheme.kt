package br.com.argos.audit

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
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
fun AuditLogo(loading: Boolean) {
    val gaze = if (loading) {
        rememberInfiniteTransition(label = "Leitura local").animateFloat(
            initialValue = 0f, targetValue = 0f,
            animationSpec = infiniteRepeatable(keyframes {
                durationMillis = 1400
                -1f at 320 using FastOutSlowInEasing
                1f at 930 using FastOutSlowInEasing
            }), label = "Pupila",
        )
    } else null
    val pupil = when {
        !loading -> MaterialTheme.colorScheme.onSurface
        isSystemInDarkTheme() -> Color(0xFF51E69D)
        else -> Color(0xFF00834B)
    }
    Box(Modifier.size(38.dp)) {
        Icon(painterResource(R.drawable.argos_frame), if (loading) "Leitura local em andamento" else null,
            Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            val unit = size.width / 48f
            drawCircle(pupil, 5f * unit, center + Offset((gaze?.value ?: 0f) * 5f * unit, 0f))
        }
    }
}

@Composable
fun RiskLabel(level: Level) {
    val dark = isSystemInDarkTheme()
    val (title, icon, color) = when (level) {
        Level.LOW -> Triple("Baixo", R.drawable.ic_low, if (dark) Color(0xFFB9C5D4) else Color(0xFF475569))
        Level.MEDIUM -> Triple("Médio", R.drawable.ic_medium, if (dark) Color(0xFFF5CD72) else Color(0xFF855400))
        Level.HIGH -> Triple("Alto", R.drawable.ic_high, if (dark) Color(0xFFFFA875) else Color(0xFFA13B00))
        Level.CRITICAL -> Triple("Crítico", R.drawable.ic_critical, if (dark) Color(0xFFFF999F) else Color(0xFFAE202A))
    }
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = if (dark) 0.10f else 0.06f)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(painterResource(icon), null, tint = color)
            Text(title, color = color, style = type.bodySmall, fontWeight = FontWeight.Bold)
        }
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
