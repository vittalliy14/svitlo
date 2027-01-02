package ua.svitlo.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** A relative's number; kept only on this phone. */
data class Relative(val name: String, val phone: String)

/** Digits and a leading plus are all a dialler needs. */
fun cleanPhone(typed: String): String = typed.filterIndexed { i, c -> c.isDigit() || (c == '+' && i == 0) }

fun Store.relatives(): List<Relative> = prefs.getString("relatives", "").orEmpty().split("\n").mapNotNull { line ->
    line.split("\t").takeIf { it.size == 2 }?.let { (name, phone) -> Relative(name, phone) }
}

private fun Store.keep(list: List<Relative>) =
    prefs.edit().putString("relatives", list.joinToString("\n") { "${it.name}\t${it.phone}" }).apply()

/** Opens the SMS app with all the numbers and the text; the person presses send. */
fun smsRelatives(ctx: Context, list: List<Relative>, text: String) {
    val to = Uri.parse("smsto:" + list.joinToString(",") { it.phone })
    runCatching { ctx.startActivity(Intent(Intent.ACTION_SENDTO, to).putExtra("sms_body", text)) }
}

@Composable
fun RelativesCard() {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var list by remember { mutableStateOf(store.relatives()) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    fun save(new: List<Relative>) {
        list = new
        store.keep(new)
    }
    AccentCard(spacing = 8.dp) {
        Text("Номери рідних", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        list.forEach { r ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${r.phone}"))) } },
                    modifier = Modifier.weight(1f)
                ) { Text("${r.name} · ${r.phone}", maxLines = 1) }
                TextButton(onClick = { save(list - r) }) { Text("✕") }
            }
        }
        OutlinedTextField(name, { name = it.replace("\n", " ").replace("\t", " ").take(20) }, Modifier.fillMaxWidth(),
            label = { Text("Ім'я") }, singleLine = true)
        OutlinedTextField(phone, { phone = it.take(20) }, Modifier.fillMaxWidth(), label = { Text("Номер телефону") },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
        Button(
            onClick = {
                save(list + Relative(name.trim(), cleanPhone(phone.trim())))
                name = ""
                phone = ""
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = name.isNotBlank() && cleanPhone(phone.trim()).length >= 3
        ) { Text("Додати номер") }
        Text("Номери зберігаються лише на цьому телефоні.", style = MaterialTheme.typography.bodySmall)
    }
}
