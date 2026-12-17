package dev.flowtap.engine

import android.graphics.Bitmap

/** Alles, was die Engine vom Geraet braucht. Implementiert vom AccessibilityService. */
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
}
