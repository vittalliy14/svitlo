package ua.svitlo.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
private fun Advice(title: String, lines: List<String>) {
    AccentCard {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        lines.forEach { line ->
            Row {
                Text("•", Modifier.width(18.dp), color = MaterialTheme.colorScheme.primary)
                Text(line, Modifier.weight(1f))
            }
        }
    }
}

/** Opens the dialler with the number; the person makes the call. */
@Composable
private fun Call(number: String, label: String) {
    val ctx = LocalContext.current
    OutlinedButton(
        onClick = {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number.replace(" ", "")))) }
        },
        modifier = Modifier.fillMaxWidth()
    ) { Text("$number · $label", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
}

@Composable
fun PsychScreen() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val player = rememberPlayer()
    Column(Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tab) {
            listOf("Поради", "Музична релаксація").forEachIndexed { i, label ->
                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label) })
            }
        }
        // Each tab keeps its own place in the scrolling.
        key(tab) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Hero(15)
                if (tab == 0) Tips() else RelaxSounds(player)
            }
        }
    }
}

@Composable
private fun Tips() {
        AccentCard(spacing = 8.dp) {
            Text("Якщо дуже важко прямо зараз", style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary)
            Text("Якщо є думки про самогубство або ви боїтеся нашкодити собі, не залишайтеся наодинці: " +
                "зателефонуйте та покличте когось поруч.")
            Call("7333", "Lifeline Ukraine, цілодобово")
            Call("112", "якщо є загроза життю")
        }
        Advice("Напад тривоги чи паніки", listOf(
            "Нагадайте собі: напад важкий, але він минає.",
            "Дихайте повільно: вдих носом на 4, видих ротом на 6. Так 2–3 хвилини.",
            "Назвіть 5 речей, які бачите, 4 відчуваєте на дотик, 3 чуєте, 2 відчуваєте на запах і 1 на смак.",
            "Поставте стопи на підлогу, розслабте плечі та щелепу.",
            "Якщо біль у грудях чи задуха виникли вперше або незвичні, телефонуйте 103."
        ))
        Advice("Коли тривога не відпускає", listOf(
            "Читайте новини у визначений час, а не весь день і не перед сном.",
            "Запишіть, що турбує, і позначте, на що можете вплинути. Зробіть один маленький крок.",
            "Рухайтеся щодня: прогулянка 15–30 хвилин уже допомагає.",
            "Менше кави, енергетиків та алкоголю.",
            "Лягайте й вставайте в один час, відкладіть телефон перед сном."
        ))
        Advice("Коли пригнічений настрій і нічого не хочеться", listOf(
            "Це не лінь і не слабкість. Депресію лікують.",
            "Оберіть одну маленьку справу на день: умитися, поїсти, вийти на вулицю.",
            "Не чекайте бажання: часто воно з'являється вже під час дії.",
            "Напишіть або подзвоніть людині, якій довіряєте. Можна сказати просто: «Мені зараз важко».",
            "Повертайтеся потроху до того, що раніше приносило радість."
        ))
        Advice("Коли звернутися по допомогу", listOf(
            "Стан триває понад два тижні або заважає спати, працювати, дбати про себе.",
            "Почніть із сімейного лікаря: він оцінить стан і за потреби направить до психолога чи психіатра.",
            "Не починайте, не змінюйте і не припиняйте ліки без лікаря."
        ))
        AccentCard(spacing = 8.dp) {
            Text("Куди зателефонувати", style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary)
            Call("7333", "Lifeline Ukraine, цілодобово")
            Call("0 800 100 102", "психологи, 10:00–20:00")
            Call("0 800 211 444", "МОМ, 10:00–20:00")
            Call("116 111", "дітям і молоді")
            Call("16 77", "НСЗУ: де отримати допомогу")
        }
        Text("Це загальні поради, а не діагноз і не заміна лікаря. Номери й години роботи могли змінитися.",
            style = MaterialTheme.typography.bodySmall)
}
