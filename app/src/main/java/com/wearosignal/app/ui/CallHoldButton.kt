package com.wearosignal.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.Icon
import com.wearosignal.app.R
import kotlinx.coroutines.delay

/**
 * Hold-to-call (owner ruling 2026-11-30): press the glyph, the rim fills over half a second
 * like a camera shutter half-press; releasing while still inside the disc AFTER the ring
 * completes places the call. A release before the ring completes, or sliding the finger off
 * the disc at (or before) release, never calls — an accidental dial is the worst failure a
 * watch composer can produce. A too-short tap is not silent (ship rule): [onTooShort] lets
 * the parent show a brief "hold to call" caption.
 *
 * The up-change is consumed so the enclosing card's own click never fires for button touches.
 */
@Composable
fun CallHoldButton(
  onCall: () -> Unit,
  onTooShort: () -> Unit,
  modifier: Modifier = Modifier,
  buttonSize: androidx.compose.ui.unit.Dp = 30.dp,
  holdMillis: Long = 500
) {
  var pressing by remember { mutableStateOf(false) }
  var progress by remember { mutableFloatStateOf(0f) }
  var justCommitted by remember { mutableStateOf(false) }
  // Wall-clock press start; the gesture loop decides armed-ness at release from this, not
  // from the animated [progress] (which trails by a frame).
  var pressStart by remember { mutableLongStateOf(0L) }
  // Live fill for the ring, driven by a ticker while pressed.
  LaunchedEffect(pressing) {
    if (pressing) {
      while (pressing) {
        progress = ((System.currentTimeMillis() - pressStart).toFloat() / holdMillis).coerceIn(0f, 1f)
        delay(16)
      }
    }
    if (!pressing) progress = 0f
  }
  LaunchedEffect(justCommitted) {
    if (justCommitted) { delay(450); justCommitted = false }
  }

  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .size(buttonSize)
      .background(
        if (justCommitted) Color(0xFF143A24) else Color(0xFF141A24),
        CircleShape
      )
      .pointerInput(holdMillis) {
        awaitEachGesture {
          val down = awaitFirstDown(false, PointerEventPass.Main)
          pressStart = System.currentTimeMillis()
          pressing = true
          var slidOut = false
          var finalChange: PointerInputChange? = null
          while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) { finalChange = change; break }
            val inside = change.position.x >= 0f && change.position.x <= size.width &&
              change.position.y >= 0f && change.position.y <= size.height
            if (!inside) slidOut = true
          }
          pressing = false
          val heldFor = System.currentTimeMillis() - pressStart
          finalChange?.consume() // whatever happened, the card's click must not fire
          when {
            finalChange != null && !slidOut && heldFor >= holdMillis -> {
              justCommitted = true
              onCall()
            }
            finalChange != null && !slidOut -> onTooShort()
          }
        }
      }
  ) {
    Icon(
      painter = painterResource(R.drawable.ic_call),
      contentDescription = "Call",
      tint = if (progress >= 1f || justCommitted) Color(0xFF4ADE80) else GlassColors.AccentCyan,
      modifier = Modifier.size(buttonSize * 0.46f)
    )
    if (pressing || justCommitted) {
      Canvas(modifier = Modifier.size(buttonSize)) {
        val pad = 1.6.dp.toPx()
        drawArc(
          color = if (progress >= 1f) Color(0xFF4ADE80) else GlassColors.AccentCyan,
          startAngle = -90f,
          sweepAngle = 360f * if (justCommitted) 1f else progress,
          useCenter = false,
          topLeft = Offset(pad, pad),
          size = Size(buttonSize.toPx() - 2 * pad, buttonSize.toPx() - 2 * pad),
          style = Stroke(width = 2.4.dp.toPx())
        )
      }
    }
  }
}
