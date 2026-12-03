// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of a Signal Wear OS fork (modified version of wearosignal by Cristian Camilo / Signal Factory).
// See FORK.md for the full modification notice.
package com.wearosignal.app.ui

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
 * Pinch-to-resize text on the chat and conversation screens (same muscle memory as Hermes
 * Wear): two-finger zoom multiplies a persisted scale; everything inside [ScaledUi] renders
 * sp text at that scale, so pinching out fits fewer, larger chats and pinching in fits more.
 * The gesture observes on the Initial pass and never consumes, so one-finger scrolling of
 * the list underneath still works.
 */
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
    awaitFirstDown(false, PointerEventPass.Initial)
    var prevDist = 0f
    while (true) {
      val ev = awaitPointerEvent(PointerEventPass.Initial)
      val pts = ev.changes.filter { it.pressed }
      if (pts.size >= 2) {
        val d = (pts[0].position - pts[1].position).getDistance()
        if (prevDist > 0f && d > 0f && d != prevDist) onScaleBy(d / prevDist)
        prevDist = d
      } else {
        prevDist = 0f
      }
      if (ev.changes.all { !it.pressed }) break
    }
  }
}
