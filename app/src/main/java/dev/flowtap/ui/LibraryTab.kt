package dev.flowtap.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import dev.flowtap.data.Store
import dev.flowtap.model.*

@Composable
fun LibraryTab(onOpenAnalysis: (String) -> Unit) {
    var tab by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            ScreenTitle("Bibliothek", "Bilder fuer die Erkennung und analysierte Bildschirme.")
        }
        TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Analysen") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Bilder") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Vorschlaege") })
        }
        when (tab) { 0 -> AnalysesList(onOpenAnalysis); 1 -> ImagesGrid(); else -> SuggestionsList() }
    }
}

@Composable
private fun ImagesGrid() {
    val scripts by Store.scripts.collectAsState()
    var ids by remember(scripts) { mutableStateOf(Store.listTemplates()) }
    var cropId by remember { mutableStateOf<String?>(null) }
    var rev by remember { mutableStateOf(0) }
    val used = remember(scripts) { scripts.flatMap { s -> s.allConds().flatMap { it.templateIds() } }.groupingBy { it }.eachCount() }
    cropId?.let { ImageCropDialog(it) { cropId = null; rev++ } }
    if (ids.isEmpty()) {
        Column(Modifier.padding(16.dp)) {
            Panel {
                Text("Noch keine Bilder", style = MaterialTheme.typography.titleMedium)
                Text("Im Flyover mit \"🖼 Bild\" ein Bild aus dem Spiel ausschneiden. Es erscheint hier und kann nachtraeglich zugeschnitten werden.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        return
    }
    key(rev) {
        LazyVerticalGrid(
            GridCells.Adaptive(150.dp), Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(ids) { id ->
                val n = used[id] ?: 0
                Panel(onClick = { cropId = id }) {
                    Store.template(id)?.let {
                        Image(it.asImageBitmap(), null, Modifier.fillMaxWidth().height(90.dp), contentScale = ContentScale.Fit)
                    }
                    Text(if (n == 0) "unbenutzt" else "${n}x genutzt", style = MaterialTheme.typography.labelMedium,
                        color = if (n == 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary)
                    Row {
                        TextButton(onClick = { cropId = id }) { Text("✂ Zuschneiden") }
                    }
                    if (n == 0) TextButton(onClick = { Store.deleteTemplate(id); ids = Store.listTemplates() }) { Text("Loeschen") }
                }
            }
        }
    }
}
