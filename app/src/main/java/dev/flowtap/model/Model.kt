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
    IMAGE("Bild"), PIXEL("Pixelfarbe"), TEXT("Text (OCR)"), VAR("Variable"), APP("App im Vordergrund")
}

@Serializable
data class Cond(
    val type: CondType = CondType.IMAGE,
    val template: String = "",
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
    TAP_IMAGE("Bild suchen & tippen", "Sucht ein Bild (optional in einem Bereich) und tippt drauf"),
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
    LOG("Log-Nachricht", "Text, {variable} wird ersetzt"),
    STOP("Script beenden", "")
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
    else -> Step(type = t, ms = 400)
}

// ---------- Beschreibungen fuer die UI / das Log ----------

private fun pct(v: Float) = (v * 100).toInt()

fun Cond.describe(): String {
    val base = when (type) {
        CondType.IMAGE -> "Bild ${template.take(4)} >= ${"%.2f".format(threshold)}" + if (region.isFull) "" else " [Bereich]"
        CondType.PIXEL -> "Pixel (${pct(x)}%,${pct(y)}%) = #${"%06X".format(color and 0xFFFFFF)}"
        CondType.TEXT -> "Text \"$text\"" + if (region.isFull) "" else " [Bereich]"
        CondType.VAR -> "$varName $op $value"
        CondType.APP -> "App $text"
    }
    return if (negate) "NICHT $base" else base
}

fun Step.describe(): String = when (type) {
    StepType.TAP -> "Tippen (${pct(x)}%, ${pct(y)}%)"
    StepType.TAP_IMAGE -> "Tippe auf ${cond.describe()}"
    StepType.SWIPE -> "Wischen (${pct(x)},${pct(y)}) -> (${pct(x2)},${pct(y2)})"
    StepType.LONG_PRESS -> "Halten (${pct(x)}%, ${pct(y)}%) ${holdMs}ms"
    StepType.WAIT -> "Warte ${ms}ms" + if (randMs > 0) " (+bis ${randMs})" else ""
    StepType.WAIT_COND -> "Warte bis ${cond.describe()} (max ${timeoutMs}ms)"
    StepType.IF -> "Wenn ${cond.describe()}"
    StepType.LOOP -> if (count == 0) "Endlos wiederholen" else "${count}x wiederholen"
    StepType.WHILE -> "Solange ${cond.describe()}"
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
    StepType.STOP -> "Script beenden"
}

// ---------- Hilfen zum Einsammeln von Templates / Aufrufen ----------

fun List<Step>.walk(f: (Step) -> Unit) {
    for (s in this) {
        f(s)
        s.body.walk(f)
        s.elseBody.walk(f)
    }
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

fun Script.allTemplates(): Set<String> =
    allConds().filter { it.type == CondType.IMAGE && it.template.isNotBlank() }.map { it.template }.toSet()

fun Script.calledScripts(): Set<String> =
    allSteps().filter { it.type == StepType.CALL && it.text.isNotBlank() }.map { it.text }.toSet()
