package dev.flowtap.engine

import android.graphics.Bitmap

/** Alles, was die Engine vom Geraet braucht. Implementiert vom AccessibilityService. */
data class NodeHit(val cx: Float, val cy: Float, val text: String, val viewId: String)

interface Device {
    val width: Int
    val height: Int
    suspend fun screenshot(): Bitmap?
    suspend fun tap(x: Float, y: Float, durMs: Long)
    suspend fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durMs: Long)
    fun back()
    fun home()
    fun launch(pkg: String): Boolean
    fun foregroundPackage(): String
    /** UI-Element ueber den Accessibility-Baum finden (Text/Beschreibung oder View-ID) */
    fun findNode(text: String, viewId: String): NodeHit?
    /** Kleinstes beschriftetes Element unter einem Bildschirmpunkt */
    fun nodeAt(x: Float, y: Float): NodeHit?
    suspend fun pinch(cx: Float, cy: Float, r1: Float, r2: Float, durMs: Long)
    fun typeText(text: String): Boolean
    /** Ein Finger haelt (hx<0 = kein Halten) waehrend ein zweiter in gleichmaessigem Abstand `taps` mal tippt - zusammen in einer Geste */
    suspend fun combo(hx: Float, hy: Float, totalMs: Long, tx: Float, ty: Float, taps: Int)
}
