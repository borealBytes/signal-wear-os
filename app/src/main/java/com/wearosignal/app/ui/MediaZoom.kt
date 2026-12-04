package com.wearosignal.app.ui

import kotlin.math.abs

/**
 * Media-viewer zoom math — ported verbatim from the Hermes Wear Kit's domain/MediaZoom
 * (owner 2026-12-03: "for images, I want to be able to zoom in and pan, just like on
 * hermes wear os"). Scale is relative to FIT (1f = image exactly fitted to the viewport).
 * Floor 0.3x fit because the round watch viewport CLIPS the corners of a fit-scaled
 * image — sub-fit + panning (letterbox slack) is what brings those corners back.
 * Double-tap keeps the fit↔2.5x cycle. Pure: no android, JVM-unit-testable.
 */
object MediaZoom {
    /** Zoom-out floor: 0.3x fit (sub-fit for round-viewport corner inspection). */
    const val MIN_SCALE = 0.3f
    const val MAX_SCALE = 6f

    /** Fit = identity scale; the double-tap "max" stop of the fit↔[FIT_MAX] cycle. */
    const val FIT = 1f
    const val FIT_MAX = 2.5f

    /** Dead-zone around fit: within this, taps dismiss and drags stay inert. */
    const val EPS = 0.05f

    fun clampScale(s: Float): Float =
        if (s.isNaN()) FIT else s.coerceIn(MIN_SCALE, MAX_SCALE)

    /** Near fit (tap-to-dismiss / pan dead-zone test). */
    fun atFit(scale: Float): Boolean = abs(scale - FIT) <= EPS

    /** Pan is meaningful whenever we are NOT at fit — zoomed in OR below fit. */
    fun panEnabled(scale: Float): Boolean = !atFit(scale)

    fun panMaxX(scale: Float, viewportW: Int): Float = abs(scale - FIT) * viewportW / 2f
    fun panMaxY(scale: Float, viewportH: Int): Float = abs(scale - FIT) * viewportH / 2f

    /** Keep a proposed translation inside the scale-dependent bounds (never throws on s<1). */
    fun clampOffset(scale: Float, x: Float, y: Float, viewportW: Int, viewportH: Int): FloatArray {
        val mx = panMaxX(scale, viewportW)
        val my = panMaxY(scale, viewportH)
        return floatArrayOf(
            if (x.isNaN()) 0f else x.coerceIn(-mx, mx),
            if (y.isNaN()) 0f else y.coerceIn(-my, my),
        )
    }
}
