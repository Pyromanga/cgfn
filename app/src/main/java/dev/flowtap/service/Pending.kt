package dev.flowtap.service

import kotlinx.coroutines.flow.MutableStateFlow

/** Auftrag aus der App: "Ort/Bereich/Bild dieses Schritts im Spiel neu waehlen" - das Flyover fuehrt ihn aus. */
enum class PendingKind { POINT, SWIPE, AREA, PIXEL, NEWIMAGE }

data class PendingReq(val scriptId: String, val targetId: String, val kind: PendingKind, val label: String)

object Pending {
    val req = MutableStateFlow<PendingReq?>(null)
}
