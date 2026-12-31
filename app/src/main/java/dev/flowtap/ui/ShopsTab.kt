package dev.flowtap.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.flowtap.data.ShopDb
import dev.flowtap.data.Store
import dev.flowtap.engine.Txt
import dev.flowtap.model.*

private fun fmt(n: Long): String = java.text.NumberFormat.getInstance(java.util.Locale.GERMANY).format(n)

/** Gesammelte Shop-Daten: suchen, nach Preis sortieren, Karte ansehen, exportieren */
@Composable
fun ShopsTab() {
    val ctx = LocalContext.current
    val shops by ShopDb.shops.collectAsState()
    var query by remember { mutableStateOf("") }
    var byPrice by remember { mutableStateOf(true) }
    var open by remember { mutableStateOf<ShopDb.Row?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val rows = remember(shops, query, byPrice) {
        val q = Txt.norm(query)
        ShopDb.rows().filter { q.isEmpty() || Txt.norm(it.item.name).contains(q) || Txt.norm(it.item.bonus).contains(q) || Txt.norm(it.shop.owner).contains(q) }
            .let { l -> if (byPrice) l.sortedWith(compareBy({ Txt.norm(it.item.name) }, { it.item.price })) else l.sortedBy { Txt.norm(it.item.name) } }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        ScreenTitle("Shops", "${shops.size} Shops, ${rows.size} Items. Gesammelt vom Shop-Scan im Markt.")
        OutlinedTextField(query, { query = it }, label = { Text("Item, Bonus oder Besitzer suchen") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            Chip("Pro Item: billigster zuerst", byPrice) { byPrice = true }
            Chip("Nur nach Name", !byPrice) { byPrice = false }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { ShopDb.share(ctx, true) }, enabled = shops.isNotEmpty()) { Text("CSV teilen") }
            OutlinedButton(onClick = { ShopDb.share(ctx, false) }, enabled = shops.isNotEmpty()) { Text("JSON teilen") }
            OutlinedButton(onClick = { confirmClear = true }, enabled = shops.isNotEmpty()) { Text("Leeren") }
        }
        OutlinedButton(onClick = {
            val sc = Script(name = "Shops scannen", steps = listOf(Step(type = StepType.SHOP_SCAN, count = 0, note = "Im Markt starten, Karte per M")))
            Store.save(sc)
        }, modifier = Modifier.padding(top = 6.dp)) { Text("Scan-Flow anlegen (Flows)") }
        if (rows.isEmpty()) {
            Text("Noch keine Daten. Lege den Scan-Flow an, stell dich in den Markt und starte ihn ueber das Flyover.", Modifier.padding(top = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.fillMaxSize().padding(top = 6.dp)) {
            items(rows) { r ->
                Column(Modifier.fillMaxWidth().clickable { open = r }.padding(vertical = 7.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(r.item.name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        Text((if (r.item.stack > 1) "${r.item.stack}x  " else "") + fmt(r.item.price), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    Text("${r.shop.owner}  -  ${r.shop.title}  ${r.shop.channel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (r.item.bonus.isNotBlank()) Text(r.item.bonus, style = MaterialTheme.typography.bodySmall)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
            }
        }
    }
    open?.let { r ->
        val shotImg = remember(r.item.shot) { if (r.item.shot.isBlank()) null else ShopDb.mapImage(r.item.shot) }
        val img = remember(r.shop.mapFile) { if (r.shop.mapFile.isBlank()) null else ShopDb.mapImage(r.shop.mapFile) }
        AlertDialog(onDismissRequest = { open = null }, confirmButton = { TextButton(onClick = { open = null }) { Text("Schliessen") } },
            title = { Text(r.item.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    if (shotImg != null) Image(shotImg.asImageBitmap(), "Item", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                    Text("Preis: ${fmt(r.item.price)} Yang  (Stack ${r.item.stack}, pro Stueck ${fmt(r.item.price / r.item.stack.coerceAtLeast(1))}, Slot ${r.item.slot})")
                    if (r.item.bonus.isNotBlank()) Text("Boni: ${r.item.bonus}")
                    Text("Shop: ${r.shop.owner} - ${r.shop.title}\n${r.shop.channel}")
                    if (img != null) Image(img.asImageBitmap(), "Karte", Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                    else Text("Kein Kartenbild gespeichert.")
                }
            })
    }
    if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false },
        confirmButton = { TextButton(onClick = { ShopDb.clear(); confirmClear = false }) { Text("Alles loeschen") } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Abbrechen") } },
        title = { Text("Shop-Daten loeschen?") }, text = { Text("Alle gespeicherten Shops und Kartenbilder werden entfernt.") })
}
