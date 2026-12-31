package dev.flowtap.data

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class ShopItem(val name: String, val price: Long, val priceText: String, val slot: Int, val stack: Int = 1, val bonus: String = "", /** Bild des Item-Popups (Dateiname), zeigt was wirklich dort steht */ val shot: String = "")

@Serializable
data class Shop(
    val owner: String,
    val title: String = "",
    val channel: String = "",
    val time: Long = 0,
    /** Kartenbild (Dateiname im Ordner shops/), mapX/mapY = Spielerposition auf der grossen Karte in Bruchteilen (-1 = unbekannt) */
    val mapFile: String = "",
    val mapX: Float = -1f,
    val mapY: Float = -1f,
    /** Eigene Koordinaten des Scanners (Joystick-Schritte ab Startpunkt, Ost = +x, Sued = +y); -9999 = unbekannt */
    val posX: Int = -9999,
    val posY: Int = -9999,
    val items: List<ShopItem> = emptyList()
)

/** Gesammelte Shop-Daten (Besitzer, Items, Preise, Position) - lokal als JSON, exportierbar als CSV/JSON */
object ShopDb {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private lateinit var dir: File
    private val _shops = MutableStateFlow<List<Shop>>(emptyList())
    val shops: StateFlow<List<Shop>> = _shops

    fun init(ctx: Context) {
        dir = File(ctx.filesDir, "shops").also { it.mkdirs() }
        val f = File(dir, "shops.json")
        if (f.exists()) runCatching { _shops.value = json.decodeFromString<List<Shop>>(f.readText()) }
    }

    @Synchronized private fun save() { runCatching { File(dir, "shops.json").writeText(json.encodeToString(_shops.value)) } }

    fun known(owner: String) = _shops.value.any { it.owner.equals(owner, true) }

    /** Gleicher Besitzer = Shop wird ersetzt (neuer Stand) */
    @Synchronized fun put(s: Shop) { _shops.value = _shops.value.filter { !it.owner.equals(s.owner, true) } + s; save() }

    @Synchronized fun clear() { _shops.value = emptyList(); dir.listFiles()?.forEach { it.delete() }; save() }

    fun saveMap(name: String, bmp: Bitmap) {
        runCatching { File(dir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 70, it) } }
    }

    fun mapImage(name: String): Bitmap? = runCatching { android.graphics.BitmapFactory.decodeFile(File(dir, name).path) }.getOrNull()

    /** Alle Items mit Shop-Angaben in einer flachen Liste (fuer Suche/Sortierung) */
    data class Row(val item: ShopItem, val shop: Shop)
    fun rows(): List<Row> = _shops.value.flatMap { s -> s.items.map { Row(it, s) } }

    fun csv(): String {
        fun q(t: String) = "\"" + t.replace("\"", "\"\"") + "\""
        val sb = StringBuilder("Item;Stack;Preis;Preis pro Stueck;Boni;Besitzer;Shopname;Kanal;Slot;KarteX;KarteY;PosX;PosY;Zeit\n")
        rows().sortedWith(compareBy({ it.item.name.lowercase() }, { it.item.price })).forEach { r ->
            sb.append(q(r.item.name)).append(';').append(r.item.stack).append(';').append(r.item.price).append(';').append(r.item.price / r.item.stack.coerceAtLeast(1)).append(';').append(q(r.item.bonus)).append(';').append(q(r.shop.owner)).append(';').append(q(r.shop.title)).append(';')
                .append(q(r.shop.channel)).append(';').append(r.item.slot).append(';')
                .append(if (r.shop.mapX >= 0) "%.3f".format(r.shop.mapX) else "").append(';').append(if (r.shop.mapY >= 0) "%.3f".format(r.shop.mapY) else "").append(';')
                .append(if (r.shop.posX > -9999) r.shop.posX.toString() else "").append(';').append(if (r.shop.posY > -9999) r.shop.posY.toString() else "").append(';').append(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.GERMANY).format(java.util.Date(r.shop.time))).append('\n')
        }
        return sb.toString()
    }

    fun share(ctx: Context, asCsv: Boolean) {
        val share = File(ctx.cacheDir, "share").also { it.mkdirs() }
        val out = File(share, if (asCsv) "flowtap_shops.csv" else "flowtap_shops.json")
        out.writeText(if (asCsv) csv() else json.encodeToString(_shops.value))
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", out)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = if (asCsv) "text/csv" else "application/json"; putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, "Shop-Daten teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
