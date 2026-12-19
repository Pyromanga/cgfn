package dev.flowtap.model

import kotlinx.serialization.Serializable

/** Was ein markiertes Element auf dem Screenshot ist */
@Serializable
enum class ElKind(val label: String, val glyph: String) {
    SUGGEST("Vorschlag", "?"),
    CLICK("Klickbar", "👆"),
    DISPLAY("Anzeige", "📊"),
    IMAGE("Bild/Symbol", "🖼"),
    INPUT("Eingabefeld", "⌨"),
    IGNORE("Ignorieren", "⊘")
}

@Serializable
data class Element(
    val id: String,
    val kind: ElKind = ElKind.SUGGEST,
    val label: String = "",
    val note: String = "",
    val region: Region = Region(),
    /** Per Texterkennung gelesener Text */
    val ocr: String = "",
    val viewId: String = "",
    /** Nur tippen, falls sichtbar (Wenn-Schritt statt blindem Tippen) */
    val optional: Boolean = false,
    /** Immer im Hintergrund abfangen (Watcher), z.B. Pop-ups */
    val watch: Boolean = false,
    /** Erkennung: auto, text oder image */
    val by: String = "auto",
    /** Bild-Id, sobald daraus ein Flow gebaut wurde */
    val template: String = "",
    /** "ui" = Bedienungshilfe, "ocr" = Texterkennung, "manual" = von Hand gezeichnet */
    val source: String = "manual",
)

@Serializable
data class TreeNode(
    val text: String = "",
    val desc: String = "",
    val viewId: String = "",
    val cls: String = "",
    val clickable: Boolean = false,
    val x: Float = 0f, val y: Float = 0f, val w: Float = 0f, val h: Float = 0f,
)

@Serializable
data class Analysis(
    val id: String = newId(),
    val name: String = "Analyse",
    val created: Long = System.currentTimeMillis(),
    val pkg: String = "",
    val width: Int = 0,
    val height: Int = 0,
    /** Ziel / Frage an die KI */
    val note: String = "",
    val elements: List<Element> = emptyList(),
    val tree: List<TreeNode> = emptyList(),
)
