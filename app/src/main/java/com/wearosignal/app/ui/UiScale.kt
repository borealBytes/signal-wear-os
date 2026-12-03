// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of a Signal Wear OS fork (modified version of wearosignal by Cristian Camilo / Signal Factory).
// See FORK.md for the full modification notice.
package com.wearosignal.app.ui

import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.wearosignal.app.AppDeps

/**
 * Pinch-to-resize on chat, list and the contact picker — a direct port of the Hermes Wear
 * Kit's Layout-D pinch law (owner: "make pinch work like we have at work"): the gesture
 * rides the full-screen container, consumes ONLY two-pointer events (a one-finger drag is
 * never touched, so scrolling always survives), the zoom multiplies onto a quantized 0.05
 * grid clamped 0.55–1.6 (same numbers as work), and a hidden double-tap anywhere resets to
 * 1.0x. Settings carries the rescue read-out + reset for when you've pinched yourself
 * illegible. [ScaledUi] scales DENSITY as well as font, per the owner's swo.26 ruling that
 * avatars and planets shrink with the text.
 */
object UiFontScale {
  const val MIN = 0.40f   // owner 2026-12-03: "it should let me scale pretty small"
  const val MAX = 1.6f
  const val DEFAULT = 1f
  private const val STEP = 0.05f
  private const val PER_UNIT = 20   // 1/STEP
  fun clamp(v: Float): Float = if (v.isNaN()) DEFAULT else v.coerceIn(MIN, MAX)
  fun quantize(v: Float): Float {
    if (v.isNaN() || v.isInfinite()) return DEFAULT
    return clamp(v).let { kotlin.math.round(it * PER_UNIT) / PER_UNIT }
  }
  /** Pinch apply: current × gesture zoom → snapped, clamped. */
  fun apply(current: Float, zoomFactor: Float): Float =
    if (zoomFactor.isNaN() || zoomFactor <= 0f) quantize(current)
    else quantize(clamp(current) * zoomFactor)
}

/** Raw double-tap (cloned from the Wear Kit): ignores child consumption — the SLC eats
 *  taps, a detectTapGestures on top would never fire. 28dp slop, no triple-tap repeat. */
fun Modifier.rawDoubleTap(onDoubleTap: () -> Unit): Modifier = pointerInput(Unit) {
  var lastUpTime = 0L
  var lastUpX = Float.NaN
  var lastUpY = Float.NaN
  val dtMs = viewConfiguration.doubleTapTimeoutMillis
  val slop = 28.dp.toPx()
  awaitEachGesture {
    awaitFirstDown(requireUnconsumed = false)
    var settled = false
    while (!settled) {
      val ev = awaitPointerEvent()
      val up = ev.changes.firstOrNull { !it.pressed && it.previousPressed }
      if (up != null) {
        settled = true
        val now = System.nanoTime() / 1_000_000L
        val x = up.position.x
        val y = up.position.y
        val dx = x - lastUpX
        val dy = y - lastUpY
        if (lastUpX.isFinite() && now - lastUpTime <= dtMs &&
            kotlin.math.sqrt(dx * dx + dy * dy) <= slop
        ) {
          lastUpX = Float.NaN
          onDoubleTap()
        } else {
          lastUpTime = now; lastUpX = x; lastUpY = y
        }
      }
    }
  }
}
@Composable
fun rememberPinchScale(): Float {
  var scale by remember { mutableFloatStateOf(AppDeps.account.uiTextScale) }
  LaunchedEffect(scale) { AppDeps.account.uiTextScale = scale }
  return scale
}

@Composable
fun ScaledUi(scale: Float, content: @Composable () -> Unit) {
  val base = LocalDensity.current
  // swo.26 (owner: "as I zoom out, the text and everything and the little users get
  // smaller too"): density scales with the pinch, not just the font — avatars, chips and
  // orbit planets shrink with the words, so zooming out genuinely fits more on screen.
  CompositionLocalProvider(LocalDensity provides Density(base.density * scale, base.fontScale * scale)) {
    content()
  }
}

fun Modifier.pinchTextScale(onScaleBy: (Float) -> Unit): Modifier = pointerInput(Unit) {
  awaitEachGesture {
    awaitFirstDown(requireUnconsumed = false)
    do {
      val ev = awaitPointerEvent()
      if (ev.changes.count { it.pressed } >= 2) {
        val zoom = ev.calculateZoom()
        if (zoom != 1f) {
          android.util.Log.d("PINCH", "font-scale z=$zoom")   // the Wear Kit's own breadcrumb
          onScaleBy(zoom)
          ev.changes.forEach { if (it.pressed) it.consume() }   // freeze the list mid-pinch
        }
      }
    } while (ev.changes.any { it.pressed })
  }
}
