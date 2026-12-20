package dev.flowtap.engine

import dev.flowtap.data.Store
import dev.flowtap.model.*

/** Prueft vor dem Start, ob alles da ist, was der Flow braucht. Liefert verstaendliche Meldungen. */
object Preflight {
    fun check(s: Script, steps: List<Step>): List<String> {
        val out = ArrayList<String>()
        fun scan(list: List<Step>, where: String) {
            list.walkAll().forEachIndexed { i, st ->
                val c = st.cond
                val uses = st.type in setOf(StepType.TAP_IMAGE, StepType.WAIT_COND, StepType.IF, StepType.WHILE, StepType.ENSURE)
                if (uses && c.type == CondType.IMAGE) {
                    val ids = c.templateIds()
                    val name = st.note.ifBlank { st.describe() }
                    if (ids.isEmpty()) out += "$where, Schritt \"$name\": es ist kein Bild gewaehlt. Im Editor: Bild neu waehlen (🎯)."
                    else if (ids.none { Store.template(it) != null }) out += "$where, Schritt \"$name\": die Bilddatei fehlt. Bild neu aufnehmen."
                }
                if (st.type == StepType.CALL && Store.get(st.text) == null) out += "$where: der aufgerufene Baustein existiert nicht mehr."
                if (st.type == StepType.LAUNCH_APP && st.text.isBlank()) out += "$where: bei \"App starten\" ist keine App gewaehlt."
            }
        }
        scan(steps, s.name)
        s.watchers.forEach { w ->
            if (w.cond.type == CondType.IMAGE && w.cond.templateIds().none { Store.template(it) != null }) out += "Watcher \"${w.name}\": Bild fehlt."
            scan(w.steps, "Watcher \"${w.name}\"")
        }
        return out.distinct()
    }

    private fun List<Step>.walkAll(): List<Step> = flatMap { listOf(it) + it.body.walkAll() + it.elseBody.walkAll() }
}
