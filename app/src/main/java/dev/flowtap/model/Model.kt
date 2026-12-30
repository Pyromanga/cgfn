package dev.flowtap.model

import kotlinx.serialization.Serializable
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString().take(8)

/** Alle Koordinaten sind RELATIV (0..1) -> Scripts laufen auf jeder Aufloesung (gleiche Ausrichtung). */
@Serializable
data class Region(val x: Float = 0f, val y: Float = 0f, val w: Float = 1f, val h: Float = 1f) {
    val isFull: Boolean get() = x <= 0.001f && y <= 0.001f && w >= 0.999f && h >= 0.999f

    fun padded(p: Float): Region {
        val nx = (x - p).coerceAtLeast(0f)
        val ny = (y - p).coerceAtLeast(0f)
        val nr = (x + w + p).coerceAtMost(1f)
        val nb = (y + h + p).coerceAtMost(1f)
        return Region(nx, ny, nr - nx, nb - ny)
    }

    companion object {
        val FULL = Region()
    }
}

enum class CondType(val label: String) {
    IMAGE("Bild"), PIXEL("Pixelfarbe"), TEXT("Text (OCR)"), NODE("UI-Element"), VAR("Variable"), APP("App im Vordergrund"), GLOW("Metin (Namensschild)"), MOTION("Bewegung im Bild")
}

@Serializable
data class Cond(
    val type: CondType = CondType.IMAGE,
    val template: String = "",
    /** Weitere Bilder: Bedingung gilt, wenn irgendeines davon gefunden wird ("Button A oder B") */
    val extra: List<String> = emptyList(),
    /** UI-Element ueber die Bedienungshilfe (bei normalen Apps; Spiele haben meist keinen UI-Baum) */
    val viewId: String = "",
    val region: Region = Region.FULL,
    val threshold: Float = 0.85f,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val color: Int = 0xFFFFFFFF.toInt(),
    val tolerance: Int = 24,
    val text: String = "",
    val ignoreCase: Boolean = true,
    val varName: String = "",
    val op: String = "==",
    val value: Int = 0,
    val negate: Boolean = false,
)

enum class StepType(val label: String, val hint: String) {
    TAP("Tippen", "Fester Punkt"),
    TAP_IMAGE("Finden & tippen", "Sucht Bild / Text / UI-Element / Farbe und tippt darauf"),
    SWIPE("Wischen", "Von A nach B"),
    LONG_PRESS("Lang druecken", "Punkt gedrueckt halten"),
    WAIT("Warten", "Feste Zeit (optional zufaellig)"),
    WAIT_COND("Warten bis ...", "Wartet auf Bild / Farbe / Text / Variable"),
    IF("Wenn ... dann ... sonst", "Verzweigung"),
    LOOP("Wiederholen", "N-mal (0 = endlos)"),
    WHILE("Solange ...", "Schleife mit Bedingung"),
    BREAK("Schleife verlassen", "Bricht die innerste Schleife ab"),
    CALL("Baustein / Script aufrufen", "Flows kombinieren / Bausteine wiederverwenden"),
    ENSURE("Sicherstellen", "Bedingung muss gelten - sonst Aktionen ausfuehren und erneut pruefen (z.B. Inventar offen)"),
    RETURN("Baustein beenden", "Springt aus dem aktuellen Baustein/Script zurueck"),
    SET_VAR("Variable setzen", "z.B. zaehler = 0"),
    ADD_VAR("Variable erhoehen", "z.B. zaehler + 1"),
    OCR_TO_VAR("Zahl lesen (OCR)", "Liest eine Zahl im Bereich in eine Variable"),
    BACK("Zurueck-Taste", ""),
    HOME("Home-Taste", ""),
    LAUNCH_APP("App starten", "Per Paketname"),
    TYPE_TEXT("Text eingeben", "In das gerade fokussierte Eingabefeld (vorher antippen)"),
    PINCH("Zoomen (Pinch)", "Zwei Finger auseinander oder zusammen"),
    LOG("Log-Nachricht", "Text, {variable} wird ersetzt"),
    STOP("Script beenden", ""),
    COMBO("Halten + schnell tippen", "Ein Finger haelt (z.B. Angriff), ein zweiter tippt mehrfach (z.B. Aufheben) - gleichzeitig"),
    SNAP_TEXT("Texte merken", "Merkt alle Texte im Bereich (z.B. vor dem Kampf)"),
    SHOP_SCAN("Shops scannen", "Markt: blaue Staende abklappern, Items + Preise + Kartenposition speichern (Anzahl = max. Shops, 0 = alle)"),
    INV_CLEAN("Inventar aufraeumen", "Offenes Inventar (Tab II): behaelt Items der Behalten-Liste, laesst alles andere fallen"),
    TAP_NEW("Neues antippen", "Tippt Texte, die seit \"Texte merken\" neu aufgetaucht sind (z.B. Beute), und hebt auf")
}

@Serializable
data class Step(
    val id: String = newId(),
    val type: StepType,
    val enabled: Boolean = true,
    val note: String = "",
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val x2: Float = 0.5f,
    val y2: Float = 0.5f,
    /** Wartezeit NACH dem Schritt (bei WAIT: die Dauer) */
    val ms: Long = 500,
    val randMs: Long = 0,
    /** Haltedauer bei Swipe / Long-Press */
    val holdMs: Long = 600,
    val count: Int = 1,
    val cond: Cond = Cond(),
    val timeoutMs: Long = 5000,
    /** Schleifen: Pause zwischen zwei Durchlaeufen (+ zufaellig bis pauseRandMs) */
    val pauseMs: Long = 0,
    val pauseRandMs: Long = 0,
    val stopOnTimeout: Boolean = false,
    val body: List<Step> = emptyList(),
    val elseBody: List<Step> = emptyList(),
    val name: String = "",
    val value: Int = 0,
    val text: String = "",
)

@Serializable
data class Watcher(
    val id: String = newId(),
    val name: String = "Watcher",
    val enabled: Boolean = true,
    val cond: Cond = Cond(),
    val steps: List<Step> = emptyList(),
    val cooldownMs: Long = 3000,
)

@Serializable
data class Script(
    val id: String = newId(),
    val name: String = "Neues Script",
    /** Wenn gesetzt: Flyover waehlt dieses Script automatisch, sobald die App im Vordergrund ist */
    val targetPackage: String = "",
    val steps: List<Step> = emptyList(),
    val watchers: List<Watcher> = emptyList(),
    /** Zufaelliger Versatz bei Taps in Pixeln */
    val jitterPx: Int = 6,
    /** Zufaellige Abweichung der Wartezeiten in Prozent */
    val timingJitterPct: Int = 15,
    val pollMs: Long = 250,
    val maxRuntimeSec: Int = 0,
    val updated: Long = 0,
    /** Baustein = wiederverwendbarer Teil-Flow (wird in anderen Scripts per "aufrufen" eingebunden) */
    val module: Boolean = false,
    val description: String = "",
    /** Haengt-Erkennung: Bild aendert sich N Sekunden nicht mehr (0 = aus) -> Baustein ausfuehren oder stoppen */
    val stuckSec: Int = 0,
    val stuckModule: String = "",
    /** Startet automatisch (nach 5 s Vorlauf), sobald targetPackage in den Vordergrund kommt */
    val autoStart: Boolean = false,
    /** Selbstheilung: Bild nicht gefunden -> andere Position/Groesse/Farbe probieren und das Bild auffrischen */
    val selfHeal: Boolean = true,
)

fun defaultStep(t: StepType): Step = when (t) {
    StepType.TAP_IMAGE -> Step(type = t, cond = Cond(type = CondType.IMAGE), timeoutMs = 5000, ms = 400)
    StepType.WAIT_COND -> Step(type = t, cond = Cond(), timeoutMs = 10000, ms = 300)
    StepType.IF, StepType.WHILE -> Step(type = t, cond = Cond(type = CondType.IMAGE))
    StepType.LOOP -> Step(type = t, count = 10)
    StepType.ENSURE -> Step(type = t, cond = Cond(), count = 3, timeoutMs = 3000, ms = 300)
    StepType.WAIT -> Step(type = t, ms = 1000)
    StepType.SET_VAR -> Step(type = t, name = "zaehler", value = 0)
    StepType.ADD_VAR -> Step(type = t, name = "zaehler", value = 1)
    StepType.OCR_TO_VAR -> Step(type = t, name = "zahl", cond = Cond(type = CondType.TEXT))
    StepType.SWIPE -> Step(type = t, x = 0.5f, y = 0.7f, x2 = 0.5f, y2 = 0.3f, holdMs = 350, ms = 400)
    StepType.LONG_PRESS -> Step(type = t, holdMs = 800, ms = 400)
    StepType.PINCH -> Step(type = t, x = 0.5f, y = 0.5f, x2 = 0.05f, y2 = 0.3f, holdMs = 500, ms = 400)
    StepType.COMBO -> Step(type = t, x = 0.5f, y = 0.5f, x2 = 0.5f, y2 = 0.5f, holdMs = 2500, count = 6, ms = 200)
    StepType.SNAP_TEXT -> Step(type = t, cond = Cond(type = CondType.TEXT))
    StepType.TAP_NEW -> Step(type = t, x = 0.5f, y = 0.5f, holdMs = 400, count = 4, ms = 1500, cond = Cond(type = CondType.TEXT))
    else -> Step(type = t, ms = 400)
}

// ---------- Beschreibungen fuer die UI / das Log ----------

private fun pct(v: Float) = (v * 100).toInt()

fun Cond.describe(): String {
    val base = when (type) {
        CondType.IMAGE -> "Bild ${template.take(4)}" + (if (extra.isNotEmpty()) " (+${extra.size})" else "") + " >= ${"%.2f".format(threshold)}" + if (region.isFull) "" else " [Bereich]"
        CondType.PIXEL -> "Pixel (${pct(x)}%,${pct(y)}%) = #${"%06X".format(color and 0xFFFFFF)}"
        CondType.TEXT -> "Text \"$text\"" + if (region.isFull) "" else " [Bereich]"
        CondType.MOTION -> "Bewegung im Bild (Figur laeuft / Kamera scrollt)" + if (region.isFull) "" else " [Bereich]"
        CondType.GLOW -> "Metin sichtbar (rotes Namensschild)"
        CondType.NODE -> "Element " + (if (viewId.isNotBlank()) viewId.substringAfterLast('/') else "\"$text\"")
        CondType.VAR -> "$varName $op $value"
        CondType.APP -> "App $text"
    }
    return if (negate) "NICHT $base" else base
}

private val POST_TYPES = setOf(
    StepType.TAP, StepType.TAP_IMAGE, StepType.SWIPE, StepType.LONG_PRESS, StepType.WAIT_COND, StepType.PINCH,
    StepType.TYPE_TEXT, StepType.BACK, StepType.HOME, StepType.LAUNCH_APP
)

fun Step.describe(): String = describeCore() + if (type in POST_TYPES && ms > 0) "  ⏱${ms}ms" else ""

fun Step.describeCore(): String = when (type) {
    StepType.TAP -> "Tippen (${pct(x)}%, ${pct(y)}%)"
    StepType.TAP_IMAGE -> "Tippe auf ${cond.describe()} (max ${timeoutMs / 1000}s)"
    StepType.SWIPE -> "Wischen (${pct(x)},${pct(y)}) -> (${pct(x2)},${pct(y2)})"
    StepType.LONG_PRESS -> "Halten (${pct(x)}%, ${pct(y)}%) ${holdMs}ms"
    StepType.WAIT -> "Warte ${ms}ms" + if (randMs > 0) " (+bis ${randMs})" else ""
    StepType.WAIT_COND -> "Warte bis ${cond.describe()} (max ${timeoutMs}ms)"
    StepType.IF -> "Wenn ${cond.describe()}"
    StepType.LOOP -> (if (count == 0) "Endlos wiederholen" else "${count}x wiederholen") + if (pauseMs > 0) ", ${pauseMs}ms Pause" else ""
    StepType.WHILE -> "Solange ${cond.describe()}" + if (pauseMs > 0) ", ${pauseMs}ms Pause" else ""
    StepType.BREAK -> "Schleife verlassen"
    StepType.CALL -> "Script ausfuehren: ${dev.flowtap.data.Store.get(text)?.name ?: "?"}"
    StepType.ENSURE -> "Sicherstellen: ${cond.describe()} (max ${count}x)"
    StepType.RETURN -> "Baustein beenden"
    StepType.SET_VAR -> "$name = $value"
    StepType.ADD_VAR -> "$name += $value"
    StepType.OCR_TO_VAR -> "Zahl lesen -> $name"
    StepType.BACK -> "Zurueck-Taste"
    StepType.HOME -> "Home-Taste"
    StepType.LAUNCH_APP -> "App starten: $text"
    StepType.LOG -> "Log: $text"
    StepType.TYPE_TEXT -> "Text eingeben: \"$text\""
    StepType.PINCH -> "Zoomen (${pct(x)}%, ${pct(y)}%) ${pct(x2)}% -> ${pct(y2)}%"
    StepType.STOP -> "Script beenden"
    StepType.COMBO -> (if (x >= 0f) "Halten (${pct(x)}%, ${pct(y)}%) + " else "") + "${count}x tippen (${pct(x2)}%, ${pct(y2)}%) in ${holdMs}ms"
    StepType.INV_CLEAN -> "Inventar aufraeumen (nur Behalten-Liste bleibt)"
    StepType.SHOP_SCAN -> "Shops scannen (max ${if (count > 0) count.toString() else "alle"})" + if (text.contains("nomap")) ", ohne Karte" else ""
    StepType.SNAP_TEXT -> "Texte merken" + if (cond.region.isFull) "" else " [Bereich]"
    StepType.TAP_NEW -> "Neues antippen (max ${count}x), danach Aufheben-Knopf (${pct(x)}%, ${pct(y)}%)" + if (cond.text.isNotBlank()) ", ignoriere: ${cond.text}" else ""
}

// ---------- Hilfen zum Einsammeln von Templates / Aufrufen ----------

fun List<Step>.walk(f: (Step) -> Unit) {
    for (s in this) {
        f(s)
        s.body.walk(f)
        s.elseBody.walk(f)
    }
}

fun List<Step>.removeDeep(id: String): List<Step> =
    filter { it.id != id }.map { it.copy(body = it.body.removeDeep(id), elseBody = it.elseBody.removeDeep(id)) }

fun List<Step>.moveDeep(id: String, d: Int): List<Step> {
    val i = indexOfFirst { it.id == id }
    if (i >= 0) {
        val j = i + d
        if (j !in indices) return this
        return toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t }
    }
    return map { it.copy(body = it.body.moveDeep(id, d), elseBody = it.elseBody.moveDeep(id, d)) }
}

fun List<Step>.dupDeep(id: String): List<Step> {
    val i = indexOfFirst { it.id == id }
    if (i >= 0) return toMutableList().also { it.add(i + 1, it[i].withNewIds()) }
    return map { it.copy(body = it.body.dupDeep(id), elseBody = it.elseBody.dupDeep(id)) }
}

fun List<Step>.mapDeep(f: (Step) -> Step): List<Step> = map {
    val n = f(it)
    n.copy(body = n.body.mapDeep(f), elseBody = n.elseBody.mapDeep(f))
}

fun Script.allSteps(): List<Step> {
    val out = ArrayList<Step>()
    steps.walk { out.add(it) }
    watchers.forEach { w -> w.steps.walk { out.add(it) } }
    return out
}

fun Script.allConds(): List<Cond> {
    val out = ArrayList<Cond>()
    allSteps().forEach { if (it.type in setOf(StepType.TAP_IMAGE, StepType.WAIT_COND, StepType.IF, StepType.WHILE, StepType.ENSURE)) out.add(it.cond) }
    watchers.forEach { out.add(it.cond) }
    return out
}

fun Cond.templateIds(): List<String> =
    if (type != CondType.IMAGE) emptyList() else (listOf(template) + extra).filter { it.isNotBlank() }

fun Script.allTemplates(): Set<String> = allConds().flatMap { it.templateIds() }.toSet()

fun Step.withNewIds(): Step = copy(id = newId(), body = body.map { it.withNewIds() }, elseBody = elseBody.map { it.withNewIds() })

fun Script.calledScripts(): Set<String> =
    allSteps().filter { it.type == StepType.CALL && it.text.isNotBlank() }.map { it.text }.toSet()
