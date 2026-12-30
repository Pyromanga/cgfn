package dev.flowtap.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.flowtap.data.Store

private val tabs = listOf("Start" to "⌂", "Flows" to "☰", "Shops" to "🏪", "Bibliothek" to "▣", "Hilfe" to "?")

@Composable
fun AppRoot(requestProjection: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    var editId by remember { mutableStateOf<String?>(null) }
    var analysisId by remember { mutableStateOf<String?>(null) }
    var intro by remember { mutableStateOf(!Store.onboarded()) }
    var pasteAi by remember { mutableStateOf(false) }

    BackHandler(enabled = editId != null || analysisId != null) {
        if (analysisId != null) analysisId = null else editId = null
    }

    val eid = editId
    val aid = analysisId
    if (intro) {
        Onboarding { Store.setOnboarded(true); intro = false }
        return
    }
    if (eid != null) { EditorScreen(eid) { editId = null }; return }
    if (aid != null) { AnalysisScreen(aid, onBack = { analysisId = null }, onEdit = { analysisId = null; editId = it; tab = 1 }); return }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i, onClick = { tab = i },
                        icon = { Text(t.second, style = MaterialTheme.typography.titleLarge) },
                        label = { Text(t.first) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> StartTab(requestProjection) { tab = 4 }
                1 -> FlowsTab(onEdit = { editId = it }, onPasteAi = { pasteAi = true })
                2 -> ShopsTab()
                3 -> LibraryTab(onOpenAnalysis = { analysisId = it })
                else -> HelpTab { intro = true }
            }
        }
    }
    if (pasteAi) PasteAiDialog(onDismiss = { pasteAi = false }, onCreated = { pasteAi = false; editId = it })
}

private class Page(val glyph: String, val title: String, val body: String)

@Composable
private fun Onboarding(onDone: () -> Unit) {
    val pages = remember {
        listOf(
            Page("◎", "Tippen, ohne zu tippen", "FlowTap fuehrt Tipps und Wischer fuer dich aus. Ohne Root, nur ueber die Bedienungshilfe von Android."),
            Page("🔍", "Es erkennt, was es sieht", "Bilder, Text, Farben und Bedienelemente. So wartet ein Flow auf den richtigen Moment, statt blind zu tippen."),
            Page("▣", "Bauen per Antippen", "Das Flyover schwebt ueber deiner App. Rahmen ziehen, Punkt waehlen, fertig. Mit Rec nimmst du Tipps einfach auf."),
            Page("📸", "Screenshot analysieren", "Markiere, was klickbar ist und was nur Anzeige ist. Daraus entsteht ein Flow, oder du teilst es mit einer KI, die den Bildschirm beschreibt und Schritte vorschlaegt.")
        )
    }
    var i by remember { mutableStateOf(0) }
    val p = pages[i]
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDone) { Text("Ueberspringen") }
            }
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                GlyphBadge(p.glyph, MaterialTheme.colorScheme.primary, 72)
                Text(p.title, style = MaterialTheme.typography.headlineLarge)
                Text(p.body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    pages.indices.forEach { k ->
                        Box(
                            Modifier.height(6.dp).width(if (k == i) 24.dp else 6.dp)
                                .background(if (k == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.extraLarge)
                        )
                    }
                }
                BigButton(if (i == pages.lastIndex) "Los geht's" else "Weiter", Modifier.fillMaxWidth()) {
                    if (i == pages.lastIndex) onDone() else i++
                }
            }
        }
    }
}
