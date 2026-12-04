package com.wearosignal.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.shape.CircleShape
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.hypot

/**
 * Full-screen pinch-zoom / pan / double-tap image viewer — the Hermes Wear Kit's
 * ZoomableMediaViewer lane, ported for Signal Wear OS (owner 2026-12-03: "for images,
 * I want to be able to zoom in and pan, just like on hermes wear os").
 *
 * ONE raw gesture lane owns every intent (the kit's hardware-proven lesson: a sibling
 * tap-detector + pinch loop starves under real-touch jitter and kills tap-close):
 *  - tap (<18dp travel, <250ms) → nothing alone; it only pairs into the double-tap
 *  - double-tap → fit ↔ 2.5×
 *  - one-finger drag past slop → pan (only away from fit; at fit drags stay inert)
 *  - two+ fingers → pinch, bounds follow the scale (overflow reach above fit,
 *    letterbox slack below — that slack is how clipped round-viewport corners come back)
 * swo.30b (owner ruling): NO close chip and NO tap-to-close — closing is the Wear back
 * gesture (edge swipe) or hardware back, via the Dialog's onDismissRequest.
 */
private class TapPairing { var lastUp = 0L; var lastX = 0f; var lastY = 0f }

@Composable
fun ZoomableImageViewer(bitmap: ImageBitmap, caption: String, onDismiss: () -> Unit) =
    ZoomableImageViewer(BitmapPainter(bitmap), caption, onDismiss)

@Composable
fun ZoomableImageViewer(painter: Painter, caption: String, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        var viewSize by remember { mutableStateOf(IntSize.Zero) }
        var scale by remember { mutableFloatStateOf(MediaZoom.FIT) }
        var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
        fun clamp(s: Float, o: androidx.compose.ui.geometry.Offset): androidx.compose.ui.geometry.Offset {
            val p = MediaZoom.clampOffset(s, o.x, o.y, viewSize.width, viewSize.height)
            return androidx.compose.ui.geometry.Offset(p[0], p[1])
        }
        val tapPair = remember { TapPairing() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .onSizeChanged { viewSize = it }
                .pointerInput(Unit) {
                    val tapSlopPx = 18.dp.toPx()
                    val tapMaxMs = 250L
                    val dblMs = viewConfiguration.doubleTapTimeoutMillis
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // awaitFirstDown returns a MUTABLE change later events rewrite in place —
                        // snapshot the anchor or drift/duration read ~0 and drags look like taps.
                        val downPos = androidx.compose.ui.geometry.Offset(down.position.x, down.position.y)
                        val downT = down.uptimeMillis
                        var multi = false
                        var movedFar = false
                        var lastX = down.position.x
                        var lastY = down.position.y
                        var upX = lastX
                        var upY = lastY
                        var prevDist = -1f
                        var lastT = downT
                        var released = false
                        while (!released) {
                            val ev = awaitPointerEvent()
                            // Claim the gesture the moment a finger is down (mid-swipe leaks stop
                            // the event stream on real devices). Tap vs drag vs pinch decided here.
                            ev.changes.forEach { if (it.pressed) it.consume() }
                            lastT = ev.changes.maxOfOrNull { it.uptimeMillis } ?: lastT
                            val pressed = ev.changes.filter { it.pressed }
                            if (pressed.isEmpty()) {
                                released = true
                                ev.changes.firstOrNull()?.let {
                                    upX = it.position.x; upY = it.position.y
                                    // Travel to the RELEASE point counts too (fast flicks emit
                                    // few MOVE events; the up position is proof it wasn't a tap).
                                    if (!movedFar && (androidx.compose.ui.geometry.Offset(upX, upY) - downPos).getDistance() > tapSlopPx) {
                                        movedFar = true
                                        android.util.Log.d("SWO", "viewer drag — tap-close disarmed")
                                    }
                                }
                            } else if (pressed.size >= 2) {
                                multi = true
                                val d = (pressed[0].position - pressed[1].position).getDistance()
                                if (prevDist > 0f && d > 0f) {
                                    val s = MediaZoom.clampScale(scale * (d / prevDist))
                                    scale = s
                                    val pan = ev.calculatePan()
                                    offset = if (MediaZoom.panEnabled(s)) clamp(s, offset + pan) else androidx.compose.ui.geometry.Offset.Zero
                                }
                                prevDist = d
                            } else {
                                val p = pressed[0].position
                                if (!movedFar && (p - downPos).getDistance() > tapSlopPx) {
                                    movedFar = true
                                    android.util.Log.d("SWO", "viewer drag — tap-close disarmed")
                                }
                                if (movedFar) {
                                    val delta = p - androidx.compose.ui.geometry.Offset(lastX, lastY)
                                    if (MediaZoom.panEnabled(scale)) offset = clamp(scale, offset + delta)
                                }
                                lastX = p.x
                                lastY = p.y
                            }
                        }
                        if (multi || movedFar || lastT - downT >= tapMaxMs) return@awaitEachGesture
                        val near = hypot((upX - tapPair.lastX).toDouble(), (upY - tapPair.lastY).toDouble()) <=
                            tapSlopPx * 1.5
                        if (tapPair.lastUp > 0L && lastT - tapPair.lastUp <= dblMs && near) {
                            tapPair.lastUp = 0L
                            android.util.Log.d("SWO", "viewer doubleTap scale=$scale")
                            if (MediaZoom.atFit(scale)) scale = MediaZoom.FIT_MAX
                            else { scale = MediaZoom.FIT; offset = androidx.compose.ui.geometry.Offset.Zero }
                        } else {
                            tapPair.lastUp = lastT
                            tapPair.lastX = upX
                            tapPair.lastY = upY
                            // swo.30b (owner: "no close button... back swipe or back button"):
                            // a lone tap does NOTHING — it can only pair into a double-tap.
                        }
                    }
                },
        ) {
            Image(
                painter = painter,
                contentDescription = caption.ifBlank { "photo" },
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
            )
            if (caption.isNotBlank()) Text(
                caption,
                style = MaterialTheme.typography.caption3,
                color = GlassColors.TextSecondary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
            )
       }
    }
}
