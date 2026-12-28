package dev.flowtap.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dev.flowtap.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Speichert Scripts als JSON-Dateien und Templates als PNG. Alles liegt im App-Ordner. */
object Store {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

    private lateinit var app: Context
    private lateinit var scriptDir: File
    private lateinit var tplDir: File
    private lateinit var anaDir: File
    private val tplCache = HashMap<String, Bitmap>()

    private val _scripts = MutableStateFlow<List<Script>>(emptyList())
    val scripts: StateFlow<List<Script>> = _scripts

    private val _currentId = MutableStateFlow("")
    val currentScriptId: StateFlow<String> = _currentId

    private val _projection = MutableStateFlow(false)
    /** true = MediaProjection (schnell), false = Bedienungshilfe-Screenshot (ohne Dialog, ab Android 11) */
    val useProjection: StateFlow<Boolean> = _projection

    private val prefs get() = app.getSharedPreferences("flowtap", Context.MODE_PRIVATE)

    private val _liveMode = MutableStateFlow(1)
    /** Live-Vorschau: 0 aus, 1 nur in den Pausen, 2 immer (blendet sich nur beim Screenshot kurz aus) */
    val liveMode: StateFlow<Int> = _liveMode
    private val _keep = MutableStateFlow(listOf("Kupferohrringe", "Silberarmband", "Guisarme"))
    /** Namen von Items, die beim Inventar-Aufraeumen behalten werden */
    val keepItems: StateFlow<List<String>> = _keep
    private val _keepBonus = MutableStateFlow(listOf("Chance auf"))
    /** Bonus-Texte im Item-Popup (blaue Zeile): Items mit einem dieser Texte werden nie gedroppt. Leer = Bonus-Regel aus */
    val keepBonus: StateFlow<List<String>> = _keepBonus
    fun setKeepBonus(l: List<String>) { _keepBonus.value = l; prefs.edit().putString("keepbonus", if (l.isEmpty()) "-" else l.joinToString("|")).apply() }
    fun setKeep(l: List<String>) {
        val removed = _keep.value.filter { o -> l.none { it.equals(o, true) } }
        _keep.value = l; prefs.edit().putString("keep", l.joinToString("|")).apply()
        // Bilder gehoeren zum Namen: faellt der Name weg, gehen seine Bilder mit
        removed.forEach { removeIconsNamed(it) }
    }

    private val _keepIcons = MutableStateFlow<List<Pair<String, Int>>>(emptyList())
    /** Gelernte Item-Bilder (id, Felder untereinander), die beim Aufraeumen behalten werden */
    val keepIcons: StateFlow<List<Pair<String, Int>>> = _keepIcons
    private val iconCache = HashMap<String, Bitmap>()
    private fun keepDir() = File(app.filesDir, "keep").also { it.mkdirs() }
    private val iconNames = HashMap<String, String>()
    private fun saveNames() = prefs.edit().putString("keepiconnames", iconNames.entries.joinToString("|") { "${it.key}=${it.value}" }).apply()
    /** Zum Bild gehoerender Item-Name ("" = aelteres Bild ohne Namen) */
    fun iconName(id: String): String = iconNames[id] ?: ""
    fun removeIconsNamed(name: String) {
        val n = dev.flowtap.engine.Txt.norm(name)
        _keepIcons.value.filter { dev.flowtap.engine.Txt.norm(iconName(it.first)) == n && n.isNotEmpty() }.forEach { removeKeepIcon(it.first) }
    }
    private fun saveIcons() = prefs.edit().putString("keepicons", _keepIcons.value.joinToString("|") { "${it.first}:${it.second}" }).apply()
    fun addKeepIcon(b: Bitmap, rows: Int = 1, name: String = "") {
        val id = java.lang.Long.toString(System.currentTimeMillis(), 36)
        if (name.isNotBlank()) { iconNames[id] = name.replace("|", " ").replace("=", " ").trim(); saveNames() }
        File(keepDir(), "$id.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        _keepIcons.value = _keepIcons.value + (id to rows); saveIcons()
    }
    fun removeKeepIcon(id: String) {
        File(keepDir(), "$id.png").delete(); iconCache.remove(id)
        if (iconNames.remove(id) != null) saveNames()
        _keepIcons.value = _keepIcons.value.filter { it.first != id }; saveIcons()
    }
    fun setKeepRows(id: String, rows: Int) { _keepIcons.value = _keepIcons.value.map { if (it.first == id) id to rows else it }; saveIcons() }
    fun keepIconBitmap(id: String): Bitmap? = iconCache[id] ?: android.graphics.BitmapFactory.decodeFile(File(keepDir(), "$id.png").path)?.also { iconCache[id] = it }

    fun setLiveMode(v: Int) { _liveMode.value = v; prefs.edit().putInt("livemode", v).apply() }

    private val _speak = MutableStateFlow(false)
    val speak: StateFlow<Boolean> = _speak
    private val _volumeStart = MutableStateFlow(false)
    /** Beide Lautstaerke-Tasten gleichzeitig: Lauf starten/stoppen (Stoppen geht immer) */
    val volumeStart: StateFlow<Boolean> = _volumeStart
    private val _uiScale = MutableStateFlow(1.3f)
    val uiScale: StateFlow<Float> = _uiScale

    fun onboarded(): Boolean = prefs.getBoolean("onboarded", false)
    fun setOnboarded(v: Boolean) { prefs.edit().putBoolean("onboarded", v).apply() }

    fun setSpeak(v: Boolean) { _speak.value = v; prefs.edit().putBoolean("speak", v).apply() }
    fun setVolumeStart(v: Boolean) { _volumeStart.value = v; prefs.edit().putBoolean("volstart", v).apply() }
    fun setUiScale(v: Float) { val c = v.coerceIn(0.8f, 1.6f); _uiScale.value = c; prefs.edit().putFloat("uiscale", c).apply() }

    // Globale Variablen: Namen mit "$" am Anfang bleiben ueber Laeufe hinweg erhalten
    private var globals: MutableMap<String, Int> = HashMap()
    fun global(name: String): Int = globals[name] ?: 0
    fun setGlobal(name: String, v: Int) {
        globals[name] = v
        val m: Map<String, Int> = globals
        prefs.edit().putString("globals", json.encodeToString(m)).apply()
    }

    // Statistik pro Script
    fun addRun(id: String, ms: Long) {
        prefs.edit().putInt("runs_$id", runs(id) + 1).putLong("ms_$id", runMs(id) + ms).apply()
    }
    fun runs(id: String): Int = prefs.getInt("runs_$id", 0)
    fun runMs(id: String): Long = prefs.getLong("ms_$id", 0L)

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        scriptDir = File(app.filesDir, "scripts").also { it.mkdirs() }
        tplDir = File(app.filesDir, "templates").also { it.mkdirs() }
        anaDir = File(app.filesDir, "analyses").also { it.mkdirs() }
        _currentId.value = prefs.getString("current", "") ?: ""
        _projection.value = prefs.getBoolean("projection", android.os.Build.VERSION.SDK_INT < 30)
        _speak.value = prefs.getBoolean("speak", false)
        _volumeStart.value = prefs.getBoolean("volstart", false)
        _uiScale.value = prefs.getFloat("uiscale", 1.3f).coerceIn(0.8f, 1.6f)
        _liveMode.value = prefs.getInt("livemode", 1)
        prefs.getString("keepiconnames", null)?.let { k -> k.split("|").forEach { e -> e.split("=").let { p -> if (p.size == 2) iconNames[p[0]] = p[1] } } }
        prefs.getString("keepicons", null)?.let { k -> _keepIcons.value = k.split("|").mapNotNull { e -> e.split(":").let { p -> if (p.size == 2) p[0] to (p[1].toIntOrNull() ?: 1) else null } } }
        prefs.getString("keepbonus", null)?.let { k -> _keepBonus.value = if (k == "-") emptyList() else k.split("|").map { it.trim() }.filter { it.isNotEmpty() } }
        prefs.getString("keep", null)?.let { k -> _keep.value = k.split("|").map { it.trim() }.filter { it.isNotEmpty() } }
        runCatching { json.decodeFromString<Map<String, Int>>(prefs.getString("globals", "{}") ?: "{}") }
            .getOrNull()?.let { globals = HashMap(it) }
        reload()
        reloadAnalyses()
    }

    // ---------- Letzter gesehener Bildschirm (Referenz fuer die Bereichs-Vorschau) ----------

    @Volatile private var lastFrameAt = 0L

    fun saveLastFrame(b: Bitmap, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastFrameAt < 20000) return
        lastFrameAt = now
        runCatching {
            val sc = 720f / b.width
            val small = if (sc < 1f) Bitmap.createScaledBitmap(b, 720, (b.height * sc).toInt(), true) else b
            File(app.filesDir, "lastframe.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        }
    }

    fun loadLastFrame(): Bitmap? {
        val f = File(app.filesDir, "lastframe.jpg")
        return if (f.exists()) BitmapFactory.decodeFile(f.path) else null
    }

    // ---------- Analysen (Screenshot + markierte Elemente) ----------

    private val _analyses = MutableStateFlow<List<Analysis>>(emptyList())
    val analyses: StateFlow<List<Analysis>> = _analyses

    private fun reloadAnalyses() {
        _analyses.value = anaDir.listFiles { f -> f.isDirectory }.orEmpty().mapNotNull {
            runCatching { json.decodeFromString<Analysis>(File(it, "analysis.json").readText()) }.getOrNull()
        }.sortedByDescending { it.created }
    }

    fun analysis(id: String): Analysis? = _analyses.value.firstOrNull { it.id == id }

    fun saveAnalysis(a: Analysis, shot: Bitmap? = null) {
        val d = File(anaDir, a.id).also { it.mkdirs() }
        File(d, "analysis.json").writeText(json.encodeToString(a))
        if (shot != null) File(d, "screen.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
        _analyses.update { l -> (l.filter { it.id != a.id } + a).sortedByDescending { it.created } }
    }

    fun loadScreenshot(id: String): Bitmap? {
        val f = File(File(anaDir, id), "screen.png")
        if (!f.exists()) return null
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 })
    }

    fun deleteAnalysis(id: String) {
        File(anaDir, id).deleteRecursively()
        _analyses.update { l -> l.filter { it.id != id } }
    }

    private fun reload() {
        val list = scriptDir.listFiles { f -> f.extension == "json" }.orEmpty().mapNotNull {
            runCatching { json.decodeFromString<Script>(it.readText()) }.getOrNull()
        }
        _scripts.value = list.sortedBy { it.name.lowercase() }
    }

    fun setCurrent(id: String) {
        _currentId.value = id
        prefs.edit().putString("current", id).apply()
    }

    fun setProjection(v: Boolean) {
        _projection.value = v
        prefs.edit().putBoolean("projection", v).apply()
    }

    fun get(id: String): Script? = _scripts.value.firstOrNull { it.id == id }

    fun save(s: Script) {
        val n = s.copy(updated = System.currentTimeMillis())
        File(scriptDir, "${n.id}.json").writeText(json.encodeToString(n))
        _scripts.update { l -> (l.filter { it.id != n.id } + n).sortedBy { it.name.lowercase() } }
    }

    fun delete(id: String) {
        File(scriptDir, "$id.json").delete()
        _scripts.update { l -> l.filter { it.id != id } }
        if (_currentId.value == id) setCurrent("")
    }

    /** Selbstheilung: neues Bild als Alternative neben dem alten eintragen (in allen Flows, die das alte nutzen) */
    fun addAlternative(oldId: String, newId: String) {
        fun fix(c: Cond): Cond = if (oldId in c.templateIds() && newId !in c.templateIds()) c.copy(extra = (c.extra + newId).takeLast(4)) else c
        _scripts.value.forEach { s ->
            if (oldId in s.allTemplates()) {
                save(s.copy(
                    steps = s.steps.mapDeep { it.copy(cond = fix(it.cond)) },
                    watchers = s.watchers.map { w -> w.copy(cond = fix(w.cond), steps = w.steps.mapDeep { it.copy(cond = fix(it.cond)) }) }
                ))
            }
        }
    }

    fun duplicate(id: String): Script? {
        val s = get(id) ?: return null
        val c = s.copy(id = newId(), name = s.name + " (Kopie)")
        save(c)
        return c
    }

    // ---------- Templates ----------

    /** Mitgeliefertes Muster-Bild (assets/templates/NAME.png) als eigene Vorlage speichern */
    fun templateFromAsset(name: String): String? = runCatching {
        val b = app.assets.open("templates/$name.png").use { BitmapFactory.decodeStream(it) }
        saveTemplate(b)
    }.getOrNull()

    private val assetCache = HashMap<String, Bitmap?>()
    /** Mitgeliefertes Bild (assets/templates/NAME.png) unveraendert laden */
    fun asset(name: String): Bitmap? = assetCache.getOrPut(name) { runCatching { app.assets.open("templates/$name.png").use { BitmapFactory.decodeStream(it) } }.getOrNull() }

    fun saveTemplate(bmp: Bitmap): String {
        val id = newId()
        File(tplDir, "$id.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        tplCache[id] = bmp
        return id
    }

    fun template(id: String): Bitmap? {
        tplCache[id]?.let { return it }
        val f = File(tplDir, "$id.png")
        if (!f.exists()) return null
        val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 })
            ?: return null
        tplCache[id] = bmp
        return bmp
    }

    /** Bild ersetzen (z.B. nach dem Zuschneiden); das Original wird einmalig als <id>.orig.png gesichert */
    fun replaceTemplate(id: String, bmp: Bitmap) {
        val cur = File(tplDir, "$id.png")
        val orig = File(tplDir, "$id.orig.png")
        if (!orig.exists() && cur.exists()) cur.copyTo(orig)
        cur.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        tplCache[id] = bmp
    }

    fun hasOriginal(id: String): Boolean = File(tplDir, "$id.orig.png").exists()

    fun restoreOriginal(id: String): Boolean {
        val orig = File(tplDir, "$id.orig.png")
        if (!orig.exists()) return false
        val bmp = BitmapFactory.decodeFile(orig.path, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }) ?: return false
        replaceTemplate(id, bmp)
        orig.delete()
        return true
    }

    fun deleteTemplate(id: String) {
        File(tplDir, "$id.orig.png").delete()
        File(tplDir, "$id.png").delete()
        tplCache.remove(id)
    }

    fun listTemplates(): List<String> =
        tplDir.listFiles { f -> f.extension == "png" && !f.name.endsWith(".orig.png") }.orEmpty().sortedByDescending { it.lastModified() }.map { it.nameWithoutExtension }

    // ---------- Export / Import (ZIP: scripts/*.json + templates/*.png) ----------

    fun export(root: Script, out: OutputStream) {
        val scripts = LinkedHashMap<String, Script>()
        fun collect(s: Script) {
            if (scripts.containsKey(s.id)) return
            scripts[s.id] = s
            s.calledScripts().mapNotNull { get(it) }.forEach { collect(it) }
        }
        collect(root)
        ZipOutputStream(out).use { zip ->
            val tpls = HashSet<String>()
            scripts.values.forEach { s ->
                zip.putNextEntry(ZipEntry("scripts/${s.id}.json"))
                zip.write(json.encodeToString(s).toByteArray())
                zip.closeEntry()
                tpls += s.allTemplates()
            }
            tpls.forEach { id ->
                val f = File(tplDir, "$id.png")
                if (f.exists()) {
                    zip.putNextEntry(ZipEntry("templates/$id.png"))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }

    /** Backup: alle Scripts + alle verwendeten Bilder */
    fun exportAll(out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            val tpls = HashSet<String>()
            _scripts.value.forEach { s ->
                zip.putNextEntry(ZipEntry("scripts/${s.id}.json"))
                zip.write(json.encodeToString(s).toByteArray())
                zip.closeEntry()
                tpls += s.allTemplates()
            }
            tpls.forEach { id ->
                val f = File(tplDir, "$id.png")
                if (f.exists()) {
                    zip.putNextEntry(ZipEntry("templates/$id.png"))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }

    /** @return Anzahl importierter Scripts */
    fun import(input: InputStream): Int {
        var n = 0
        ZipInputStream(input).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val name = e.name.substringAfterLast('/')
                if (e.name.startsWith("scripts/") && name.endsWith(".json")) {
                    runCatching { json.decodeFromString<Script>(zip.readBytes().decodeToString()) }
                        .getOrNull()?.let { save(it); n++ }
                } else if (e.name.startsWith("templates/") && name.endsWith(".png") && !name.contains("..")) {
                    File(tplDir, name).outputStream().use { zip.copyTo(it) }
                    tplCache.remove(name.removeSuffix(".png"))
                }
            }
        }
        return n
    }
}
