package ua.svitlo.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** When the quiet hours begin and end. */
@Composable
fun QuietHoursPickers() {
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var from by remember { mutableIntStateOf(store.quietFrom) }
    var to by remember { mutableIntStateOf(store.quietTo) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HourButton("з", from, Modifier.weight(1f)) { from = it; store.quietFrom = it }
        HourButton("до", to, Modifier.weight(1f)) { to = it; store.quietTo = it }
    }
    if (from == to) Text("Однаковий час: тихих годин немає.", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun HourButton(word: String, hour: Int, modifier: Modifier, onChoose: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$word %02d:00 ▾".format(hour))
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            (0..23).forEach { h ->
                DropdownMenuItem(text = { Text("%02d:00".format(h)) }, onClick = { open = false; onChoose(h) })
            }
        }
    }
}
