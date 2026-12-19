package dev.flowtap.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun HelpTab(onReplayIntro: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<String?>(null) }
    val q = query.trim().lowercase()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ScreenTitle("Hilfe", "Jeder Knopf, mit Beispiel.")
        OutlinedTextField(
            query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text("Suchen, z.B. Swipe, Watcher, Login") }
        )
        var shown = 0
        HelpData.sections.forEach { sec ->
            val list = sec.entries.filter { q.isEmpty() || it.title.lowercase().contains(q) || it.body.lowercase().contains(q) || it.example.lowercase().contains(q) }
            if (list.isEmpty()) return@forEach
            shown += list.size
            SectionTitle(sec.title)
            if (q.isEmpty()) Text(sec.intro, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            list.forEach { e ->
                val key = sec.title + "/" + e.title
                val isOpen = open == key || q.isNotEmpty()
                Panel(Modifier.animateContentSize(), onClick = { open = if (open == key) null else key }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(e.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        Text(if (isOpen) "−" else "+", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge)
                    }
                    if (isOpen) {
                        Text(e.body, style = MaterialTheme.typography.bodyMedium)
                        if (e.example.isNotEmpty()) {
                            Text(
                                "Beispiel: " + e.example, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }
            }
        }
        if (shown == 0) Panel { Text("Nichts gefunden. Probiere ein kuerzeres Wort.", style = MaterialTheme.typography.bodyMedium) }
        TextButton(onClick = onReplayIntro) { Text("Einfuehrung nochmal ansehen") }
        Spacer(Modifier.height(16.dp))
    }
}
