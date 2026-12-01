package com.wearosignal.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.CircularProgressIndicator

// Orb palette ported from Hermes Wear OS voice/TalkOrb.kt (dev.hermes.wearos.voice, branch
// feat/voiceout): launcher-dark disc, pressed BRIGHTENS the slate so the hold is visible on the
// dark disc. Kept verbatim so the two apps' main buttons read as one family.
private val OrbIdle = Color(0xFF0D1117)
private val OrbPressed = Color(0xFF3A4A66)
private val OrbRim = Color(0x33FFFFFF)

/**
 * The Hermes-style orb: a launcher-dark disc with a white tintable glyph that brightens to full
 * white while pressed. Tap-only by design — the TalkOrb's hold-to-dial lane belongs to Hermes'
 * PTT semantics, which this app doesn't have; the visual language (flat dark disc, press
 * brighten, hairline rim) is what rides over.
 */
@Composable
fun OrbButton(
  glyphRes: Int,
  contentDescription: String?,
  onTap: () -> Unit,
  onLongPress: () -> Unit = onTap,
  showSpinner: Boolean = false,
  modifier: Modifier = Modifier,
  diameter: Dp = 46.dp,
) {
  var pressed by remember { mutableStateOf(false) }
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .size(diameter)
      .clip(CircleShape)
      .background(if (pressed) OrbPressed else OrbIdle)
      .border(1.dp, OrbRim, CircleShape)
      .pointerInput(onTap, onLongPress) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          pressed = true
          // Wait for the finger to leave the disc (up or cancel), TalkOrb-style raw stream.
          var upAt = down.uptimeMillis
          while (true) {
            val ev = awaitPointerEvent()
            if (ev.changes.none { it.pressed }) { upAt = ev.changes.first().uptimeMillis; break }
            ev.changes.forEach { if (it.pressed) it.consume() }
          }
          pressed = false
          if (upAt - down.uptimeMillis >= 400L) onLongPress() else onTap()
        }
      },
  ) {
    if (showSpinner) {
      CircularProgressIndicator(
        modifier = Modifier.size(diameter * 0.52f),
        strokeWidth = 2.dp
      )
    } else {
      Image(
        painter = painterResource(glyphRes),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        colorFilter = ColorFilter.tint(if (pressed) Color.White else Color.White.copy(alpha = 0.92f)),
        modifier = Modifier.size(diameter * 0.52f),
      )
    }
  }
}
