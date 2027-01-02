package ua.svitlo.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The look of one menu page: its own colour, picture and words in the banner. */
private class PageStyle(val bright: Color, val deep: Color, val icon: Int, val title: String, val hint: String)

private fun page(tab: Int): PageStyle = when (tab) {
    0 -> PageStyle(Color(0xFFFFC247), Color(0xFF8A5A00), R.drawable.ic_home, "Світло вдома", "Графік відключень для ваших черг")
    2 -> PageStyle(Color(0xFF5BC0FF), Color(0xFF0B6396), R.drawable.ic_weather, "Погода", "Зараз, по годинах і на тиждень")
    3 -> PageStyle(Color(0xFFFF7A70), Color(0xFFB3261E), R.drawable.ic_map, "Тривоги України", "Де зараз оголошено тривогу")
    4 -> PageStyle(Color(0xFFFF9D4D), Color(0xFF9A4600), R.drawable.ic_threats, "Що летить у небі",
        "Натисніть на назву загрози, щоб дізнатися, як уберегтися.")
    5 -> PageStyle(Color(0xFFA9B8FF), Color(0xFF3A4BA8), R.drawable.ic_settings, "Налаштування", "Нагадування, голос і робота у фоні")
    6 -> PageStyle(Color(0xFF6FD3E8), Color(0xFF00687A), R.drawable.ic_stats, "Статистика", "Скільки годин без світла за графіком")
    7 -> PageStyle(Color(0xFF7FD67F), Color(0xFF2E6B2E), R.drawable.ic_bag, "Будьте готові", "Позначайте, що вже зібрано")
    8 -> PageStyle(Color(0xFFFF6E7F), Color(0xFFB00038), R.drawable.ic_phone, "Екстрені виклики", "Натисніть, щоб зателефонувати")
    9 -> PageStyle(Color(0xFF4DD6C1), Color(0xFF00695C), R.drawable.ic_safe, "Повідомте рідним", "Повідомлення з вашими координатами")
    11 -> PageStyle(Color(0xFFC5E063), Color(0xFF56690A), R.drawable.ic_battery, "Запас енергії", "На скільки вистачить заряду")
    12 -> PageStyle(Color(0xFFFF8FA3), Color(0xFFA3244A), R.drawable.ic_aid, "Перша допомога", "Що робити до приїзду медиків")
    13 -> PageStyle(Color(0xFFFFD54F), Color(0xFF7A5C00), R.drawable.ic_shield, "Безпека під час відключень", "Прості правила на час відключень")
    14 -> PageStyle(Color(0xFF8FE3A5), Color(0xFF1B6B3A), R.drawable.ic_update, "Оновлення", "Нові версії застосунку")
    15 -> PageStyle(Color(0xFFF4A3D4), Color(0xFF8E2F6B), R.drawable.ic_mind, "Ви не самі", "Як впоратися з тривогою та депресією")
    16 -> PageStyle(Color(0xFF7EC8FF), Color(0xFF1D5A99), R.drawable.ic_news, "Новини", "Відключення світла у вашій області")
    else -> PageStyle(Color(0xFFD3A6FF), Color(0xFF6E35A8), R.drawable.ic_bolt, "XSvitlo", "Про застосунок")
}

private val NIGHT_TOP = Color(0xFF0B1026)

@Composable
fun pageColor(tab: Int): Color = page(tab).let { if (isSystemInDarkTheme()) it.bright else it.deep }

/** Buttons, ticks, switches and chips of a page take the page's colour. */
@Composable
fun PageTheme(tab: Int, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val accent = pageColor(tab)
    val base = MaterialTheme.colorScheme
    val soft = lerp(base.surface, accent, if (dark) .28f else .18f)
    MaterialTheme(
        colorScheme = base.copy(
            primary = accent,
            onPrimary = if (dark) Color(0xFF14121A) else Color.White,
            primaryContainer = soft,
            onPrimaryContainer = base.onSurface,
            secondaryContainer = soft,
            onSecondaryContainer = base.onSurface,
            surfaceContainerHighest = lerp(base.surfaceContainerHighest, accent, .05f)
        ),
        shapes = MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(12.dp)),
        content = content
    )
}

/** The banner at the top of every menu page; [short] leaves more room for a map. */
@Composable
fun Hero(tab: Int, modifier: Modifier = Modifier, short: Boolean = false) {
    val style = page(tab)
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(NIGHT_TOP, lerp(NIGHT_TOP, style.deep, .75f))))
    ) {
        // Rings of light in the corner and a few stars.
        Canvas(Modifier.matchParentSize()) {
            val corner = Offset(size.width - 18.dp.toPx(), 10.dp.toPx())
            listOf(34, 58, 84).forEach {
                drawCircle(style.bright.copy(alpha = .16f), it.dp.toPx(), corner, style = Stroke(2.dp.toPx()))
            }
            listOf(.55f to .18f, .68f to .72f, .81f to .52f).forEach { (x, y) ->
                drawCircle(Color.White.copy(alpha = .55f), 1.5.dp.toPx(), Offset(size.width * x, size.height * y))
            }
        }
        Row(Modifier.padding(horizontal = 16.dp, vertical = if (short) 8.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(if (short) 34.dp else 52.dp).background(if (style.icon == R.drawable.ic_bolt) Color.White else style.bright, CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(painterResource(style.icon), null, Modifier.size(if (short) 22.dp else 30.dp),
                    // The app's own icon keeps its colours.
                    tint = if (style.icon == R.drawable.ic_bolt) Color.Unspecified else NIGHT_TOP)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(style.title, color = Color.White,
                    style = if (short) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
                if (!short) Text(style.hint, color = Color(0xFFD5DBF0), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** The card used on every page: rounded, with a coloured strip on the left. */
@Composable
fun AccentCard(
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    spacing: Dp = 6.dp,
    padding: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
        Column(
            Modifier.fillMaxWidth().drawBehind {
                val w = 5.dp.toPx()
                drawRoundRect(accent, Offset(7.dp.toPx(), 12.dp.toPx()),
                    Size(w, (size.height - 24.dp.toPx()).coerceAtLeast(0f)), CornerRadius(w / 2))
            }.padding(start = 22.dp, end = 14.dp, top = padding, bottom = padding),
            verticalArrangement = Arrangement.spacedBy(spacing), content = content
        )
    }
}
