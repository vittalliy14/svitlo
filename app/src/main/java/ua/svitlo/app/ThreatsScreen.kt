package ua.svitlo.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

private enum class Flight { STRAIGHT, LOW, ARC, DIVE, GLIDE, CIRCLE, HOVER, GROUND }

private class Threat(
    val name: String,
    val icon: Int,
    val color: Color,
    val flight: Flight,
    val about: String,
    val signs: String,
    val actions: List<String>
)

private val THREATS = listOf(
    Threat(
        "Ударні дрони («Шахед»)", R.drawable.threat_shahed, Color(0xFFE67E22), Flight.STRAIGHT,
        "Безпілотник із вибухівкою, який летить до цілі та вибухає від удару. Часто атакують групами, нерідко вночі.",
        "Гучний гул двигуна, схожий на мопед або бензопилу. Реактивні дрони летять значно швидше, тому часу на реакцію менше.",
        listOf(
            "Перейдіть в укриття. Якщо це неможливо, сховайтеся за двома стінами, подалі від вікон.",
            "Не виходьте на балкон і не знімайте на відео дрони та роботу ППО.",
            "На вулиці тримайтеся подалі від вікон, автозаправок і важливих об'єктів."
        )
    ),
    Threat(
        "Крилаті ракети", R.drawable.threat_cruise, Color(0xFF8E44AD), Flight.LOW,
        "Ракета з крилами та реактивним двигуном. Летить низько, огинає рельєф і може змінювати напрямок.",
        "Реактивний гул або свист. Напрямок польоту може раптово змінитися, тому не чекайте, доки ракета наблизиться.",
        listOf(
            "Одразу прямуйте в укриття.",
            "Якщо не встигаєте, скористайтеся правилом двох стін.",
            "Не виходьте після першого вибуху: може бути кілька хвиль. Чекайте відбою."
        )
    ),
    Threat(
        "Балістичні ракети", R.drawable.threat_ballistic, Color(0xFFC0392B), Flight.ARC,
        "Ракета, що піднімається високо й падає на ціль з дуже великою швидкістю.",
        "Може долетіти за лічені хвилини після пуску. Інколи вибух чути раніше, ніж пролунає сирена.",
        listOf(
            "Не гайте жодної секунди: негайно в укриття.",
            "Якщо укриття далеко, відійдіть від вікон за дві стіни та ляжте на підлогу.",
            "На відкритому місці ляжте в заглибину й прикрийте голову руками."
        )
    ),
    Threat(
        "Аеробалістичні ракети («Кинджал»)", R.drawable.threat_kinzhal, Color(0xFFD81B60), Flight.DIVE,
        "Ракета, яку запускають з літака (наприклад, МіГ-31К). Летить надзвичайно швидко.",
        "Коли злітає МіГ-31К, тривогу можуть оголосити по всій країні. Після пуску часу майже немає.",
        listOf(
            "Почувши тривогу, одразу прямуйте в укриття.",
            "Не чекайте на повідомлення про пуск.",
            "Залишайтеся в укритті до відбою."
        )
    ),
    Threat(
        "Керовані авіабомби (КАБ)", R.drawable.threat_kab, Color(0xFF795548), Flight.GLIDE,
        "Важка бомба з крилами та системою наведення, яку літак скидає на відстані від цілі. Має велику руйнівну силу. Найбільше загрожує прифронтовим і прикордонним районам.",
        "Підліт короткий і майже непомітний: на звук покладатися не можна.",
        listOf(
            "Спускайтеся в підвал або захисну споруду.",
            "Не залишайтеся біля вікон і на верхніх поверхах.",
            "Якщо оголошено евакуацію з вашого району, не відкладайте її."
        )
    ),
    Threat(
        "Розвідувальні дрони", R.drawable.threat_recon, Color(0xFF2E86C1), Flight.CIRCLE,
        "Безпілотник, який стежить за місцевістю та може наводити удар.",
        "Тихий, летить високо, часто кружляє над одним місцем.",
        listOf(
            "Не збирайтеся групами на відкритому місці та зайдіть у приміщення.",
            "Не публікуйте фото й місця розташування військових та об'єктів.",
            "Повідомте про дрон поліцію за номером 102."
        )
    ),
    Threat(
        "FPV-дрони та баражуючі боєприпаси", R.drawable.threat_fpv, Color(0xFF16A085), Flight.HOVER,
        "Невеликі керовані дрони з вибухівкою. Найбільш небезпечні поблизу лінії фронту.",
        "Тонке дзижчання, дрон може зависати та переслідувати ціль.",
        listOf(
            "Сховайтеся в будівлі, подалі від вікон і дверей.",
            "Не залишайтеся на відкритому місці.",
            "Не наближайтеся до дрона, що впав: він може вибухнути."
        )
    ),
    Threat(
        "Уламки та нерозірвані боєприпаси", R.drawable.threat_debris, Color(0xFFB7950B), Flight.GROUND,
        "Після роботи ППО або удару на землі можуть залишитися уламки та частини з вибухівкою.",
        "Незнайомі металеві чи пластикові частини, дроти, корпуси. Вони небезпечні, навіть якщо виглядають нешкідливо.",
        listOf(
            "Не торкайтеся, не переміщуйте та не наближайтеся.",
            "Відійдіть якомога далі та попередьте інших.",
            "Зателефонуйте 101 (ДСНС) або 102 (поліція)."
        )
    )
)

private val NIGHT = listOf(Color(0xFF0B1026), Color(0xFF2B3A67))

@Composable
fun ThreatsScreen() {
    var open by rememberSaveable { mutableIntStateOf(-1) }
    BackHandler(enabled = open >= 0) { open = -1 }
    val threat = THREATS.getOrNull(open)
    if (threat == null) ThreatList { open = it } else ThreatPage(threat) { open = -1 }
}

@Composable
private fun ThreatList(onOpen: (Int) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                .background(Brush.verticalGradient(NIGHT)).padding(18.dp)
        ) {
            Text("Що летить у небі", style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Text("Натисніть на назву загрози, щоб дізнатися, як уберегтися.",
                style = MaterialTheme.typography.bodyMedium, color = Color(0xFFC9D1EE))
        }
        THREATS.forEachIndexed { i, t ->
            Card(onClick = { onOpen(i) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(width = 5.dp, height = 36.dp).background(t.color, RoundedCornerShape(3.dp)))
                    Spacer(Modifier.width(12.dp))
                    // The small picture stands right after the name.
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Text(t.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.size(34.dp).background(t.color, CircleShape), contentAlignment = Alignment.Center) {
                            Icon(painterResource(t.icon), null, Modifier.size(24.dp), tint = Color.White)
                        }
                    }
                    Text("›", style = MaterialTheme.typography.headlineSmall, color = t.color)
                }
            }
        }
        Text("Під час тривоги стежте за повідомленнями Повітряних Сил та ДСНС.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ThreatPage(t: Threat, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TextButton(onClick = onBack) { Text("‹ До переліку загроз") }
        Illustration(t)
        Text(t.name, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
        Section("Що це", t.color) { Text(t.about) }
        Section("Як розпізнати", t.color) { Text(t.signs) }
        Section("Як діяти", t.color) {
            t.actions.forEachIndexed { i, action ->
                Row {
                    Text("${i + 1}. ", color = t.color, style = MaterialTheme.typography.titleMedium)
                    Text(action)
                }
            }
        }
        Text("Малюнок умовний. Поради загальні: виконуйте вказівки ДСНС і місцевої влади.",
            style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Section(title: String, color: Color, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = color)
            content()
        }
    }
}

/** Night sky over a town, the threat itself and the way it moves. */
@Composable
private fun Illustration(t: Threat) {
    val painter = painterResource(t.icon)
    Canvas(Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(20.dp))) {
        val w = size.width
        val h = size.height
        fun at(x: Float, y: Float) = Offset(w * x, h * y)
        drawRect(Brush.verticalGradient(NIGHT))
        listOf(.06f to .12f, .18f to .30f, .31f to .08f, .47f to .22f, .58f to .06f, .69f to .34f, .93f to .41f, .40f to .45f)
            .forEach { (x, y) -> drawCircle(Color.White.copy(alpha = .7f), 1.5.dp.toPx(), at(x, y)) }
        drawCircle(Color(0xFFF4E9B8), h * .08f, at(.86f, .17f))
        drawTown()

        val dash = Stroke(3.dp.toPx(), cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx())))
        fun trail(path: Path) = drawPath(path, t.color, style = dash)
        fun craft(x: Float, y: Float, side: Float, angle: Float) {
            val px = w * side
            val center = at(x, y)
            drawCircle(t.color.copy(alpha = .28f), px * .62f, center)
            rotate(angle, center) {
                translate(center.x - px / 2, center.y - px / 2) {
                    with(painter) { draw(Size(px, px), colorFilter = ColorFilter.tint(Color.White)) }
                }
            }
        }
        when (t.flight) {
            Flight.STRAIGHT -> {
                trail(Path().apply { moveTo(0f, h * .30f); lineTo(w * .45f, h * .38f) })
                craft(.62f, .42f, .34f, 10f)
                craft(.22f, .17f, .13f, 10f)
                craft(.20f, .55f, .10f, 10f)
            }
            Flight.LOW -> {
                trail(Path().apply {
                    moveTo(0f, h * .62f)
                    cubicTo(w * .15f, h * .38f, w * .25f, h * .75f, w * .45f, h * .55f)
                })
                craft(.64f, .52f, .36f, -6f)
            }
            Flight.ARC -> {
                trail(Path().apply { moveTo(w * .03f, h * .75f); quadraticTo(w * .32f, -h * .25f, w * .64f, h * .34f) })
                craft(.72f, .48f, .32f, 48f)
            }
            Flight.DIVE -> {
                trail(Path().apply { moveTo(w * .05f, h * .04f); lineTo(w * .55f, h * .42f) })
                craft(.68f, .50f, .36f, 32f)
            }
            Flight.GLIDE -> {
                trail(Path().apply { moveTo(w * .06f, h * .18f); quadraticTo(w * .40f, h * .18f, w * .58f, h * .44f) })
                craft(.68f, .53f, .32f, 30f)
            }
            Flight.CIRCLE -> {
                drawOval(t.color, at(.24f, .18f), Size(w * .52f, h * .44f), style = dash)
                craft(.68f, .30f, .28f, 25f)
                drawLine(t.color.copy(alpha = .5f), at(.68f, .36f), at(.50f, .84f), 2.dp.toPx())
                drawLine(t.color.copy(alpha = .5f), at(.68f, .36f), at(.70f, .84f), 2.dp.toPx())
            }
            Flight.HOVER -> {
                craft(.52f, .40f, .34f, 0f)
                listOf(.22f, .82f).forEach { x ->
                    drawArc(t.color, if (x < .5f) 120f else -60f, 120f, false, at(x - .06f, .30f), Size(w * .12f, h * .20f),
                        style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                }
            }
            Flight.GROUND -> craft(.50f, .56f, .38f, 0f)
        }
    }
}

private fun DrawScope.drawTown() {
    val w = size.width
    val h = size.height
    val dark = Color(0xFF05070F)
    val heights = listOf(.14f, .22f, .11f, .18f, .09f, .25f, .13f, .17f, .10f, .20f, .12f, .16f)
    val step = w / heights.size
    heights.forEachIndexed { i, k ->
        val top = h * (1 - k)
        drawRect(dark, Offset(i * step, top), Size(step * .86f, h * k))
        if (i % 2 == 0) drawRect(Color(0xFFF2C94C), Offset(i * step + step * .25f, top + h * .03f), Size(step * .14f, h * .025f))
    }
    drawRect(dark, Offset(0f, h * .95f), Size(w, h * .05f))
}
