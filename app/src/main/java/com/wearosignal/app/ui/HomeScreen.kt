package com.wearosignal.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.Text
import com.wearosignal.app.R
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

/**
 * The single-orb home (fork redesign, modelled on Hermes Wear OS): exactly two screens —
 * the conversation list (page 0) and the open thread (page 1) — joined by left/right swipe,
 * with ONE floating orb above both. The physical back button LOOPS the pair (Hermes'
 * "the app shouldn't quit unless I hit the home button" doctrine): back from the thread
 * lands on the list, back from the list swings to the thread. The orb glyph is the
 * configured tap action — voice note by default — and its position is a setting. HOLDING
 * the orb (>=400 ms) fans out the four old main-screen buttons as PLANETS orbiting above
 * the orb (Settings / Keyboard / Sync / New message); tapping a planet fires it and folds
 * the fan away, and tapping the orb while fanned just folds it.
 */
@Composable
fun HomeScreen(
  pagerState: PagerState,
  orbStyle: String,
  orbAction: String,
  orbPosition: String,
  polling: Boolean,
  onOpenSettings: () -> Unit,
  onOpenKeyboard: () -> Unit,
  onOpenTalk: () -> Unit,
  onPoll: () -> Unit,
  onNewConversation: () -> Unit,
  listPage: @Composable () -> Unit,
  threadPage: @Composable () -> Unit
) {
  val scope = rememberCoroutineScope()

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Brush.radialGradient(colors = listOf(Color(0xFF0E1729), Color(0xFF000000))))
  ) {
    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
      Box(modifier = Modifier.fillMaxSize()) {
        if (page == 0) listPage() else threadPage()
      }
    }

    // Physical back LOOPS the two screens instead of quitting (Hermes BackRing doctrine).
    androidx.activity.compose.BackHandler {
      scope.launch {
        val next = if (pagerState.currentPage == 0) 1 else 0
        pagerState.animateScrollToPage(next)
      }
    }

    val orbAlign = when (orbPosition) {
      "bottom-left" -> Alignment.BottomStart
      "bottom-right" -> Alignment.BottomEnd
      else -> Alignment.BottomCenter
    }
    val orbPad = if (orbPosition == "bottom-center") {
      PaddingValues(bottom = 10.dp)
    } else {
      PaddingValues(bottom = 10.dp, start = 22.dp, end = 22.dp)
    }
    HomeOrb(
      modifier = Modifier.align(orbAlign).padding(orbPad),
      orbStyle = orbStyle,
      orbAction = orbAction,
      orbPosition = orbPosition,
      polling = polling,
      onOpenSettings = onOpenSettings,
      onOpenKeyboard = onOpenKeyboard,
      onOpenTalk = onOpenTalk,
      onPoll = onPoll,
      onNewConversation = onNewConversation
    )
  }
}

/** One planet of the fan: a glyph, its a11y label, and what its tap fires. */
private class Planet(val glyphRes: Int, val labelRes: Int, val fire: () -> Unit)

/**
 * The one orb, placed and wired per the Main-button settings, plus the planet fan that
 * replaces the old five-button bar. Angles are degrees from the orb centre, measured
 * anti-clockwise from +x, and the fan always opens skyward: an orb parked in a bottom
 * corner fans toward the middle of the screen so no planet rides under the bezel.
 */
@Composable
private fun HomeOrb(
  modifier: Modifier,
  orbStyle: String,
  orbAction: String,
  orbPosition: String,
  polling: Boolean,
  onOpenSettings: () -> Unit,
  onOpenKeyboard: () -> Unit,
  onOpenTalk: () -> Unit,
  onPoll: () -> Unit,
  onNewConversation: () -> Unit
) {
  var expanded by remember { mutableStateOf(false) }
  val glyph = when (orbAction) {
    "talk" -> R.drawable.ic_mic
    "keyboard" -> R.drawable.ic_keyboard
    "poll" -> R.drawable.ic_refresh
    else -> R.drawable.ic_settings
  }
  val label = stringResource(
    when (orbAction) {
      "talk" -> R.string.main_button_action_talk
      "keyboard" -> R.string.main_button_action_keyboard
      "poll" -> R.string.conversations_check
      else -> R.string.conversations_settings
    }
  )
  val fire: () -> Unit = when (orbAction) {
    "talk" -> onOpenTalk
    "keyboard" -> onOpenKeyboard
    "poll" -> { { if (!polling) onPoll() } }
    else -> onOpenSettings
  }
  // Tap = the configured action (voice note by default); while fanned, tap only folds.
  val tap: () -> Unit = { if (expanded) expanded = false else fire() }
  val toggle: () -> Unit = { expanded = !expanded }

  val planets = listOf(
    Planet(R.drawable.ic_settings, R.string.conversations_settings, onOpenSettings),
    Planet(R.drawable.ic_keyboard, R.string.main_button_action_keyboard, onOpenKeyboard),
    Planet(R.drawable.ic_refresh, R.string.conversations_check, { if (!polling) onPoll() }),
    Planet(R.drawable.ic_message, R.string.conversations_new_message, onNewConversation)
  )
  // Fan geometry per docked corner (see KDoc). 4 planets, left-to-right along the arc.
  val angles = when (orbPosition) {
    "bottom-left" -> listOf(110.0, 70.0, 30.0, -6.0)
    "bottom-right" -> listOf(70.0, 110.0, 150.0, 186.0)
    else -> listOf(158.0, 114.0, 66.0, 22.0)
  }
  val orbit = 54.dp          // planet-centre distance from orb centre
  val planetSize = 34.dp     // touch-friendly disc, smaller than the 46dp orb
  val topLeftFix = (46.dp - planetSize) / 2  // orb top-left -> planet top-left at dx=dy=0

  Box(modifier = modifier) {
    AnimatedVisibility(
      visible = expanded,
      enter = fadeIn(tween(140)) + scaleIn(tween(200), initialScale = 0.3f),
      exit = fadeOut(tween(120)) + scaleOut(tween(160), targetScale = 0.3f)
    ) {
      planets.forEachIndexed { idx, p ->
        val a = Math.toRadians(angles[idx])
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .offset(
              x = topLeftFix + orbit * cos(a).toFloat(),
              y = topLeftFix - orbit * sin(a).toFloat()
            )
            .size(planetSize)
            .clip(CircleShape)
            .background(OrbPlanetFill)
            .border(1.dp, OrbRim, CircleShape)
            .clickable(onClick = { expanded = false; p.fire() })
        ) {
          Image(
            painter = painterResource(p.glyphRes),
            contentDescription = stringResource(p.labelRes),
            colorFilter = ColorFilter.tint(Color.White.copy(alpha = 0.92f)),
            modifier = Modifier.size(18.dp)
          )
        }
      }
    }
    if (orbStyle == "orb") {
      OrbButton(
        glyphRes = glyph,
        contentDescription = label,
        onTap = tap,
        onLongPress = toggle,
        showSpinner = polling && orbAction == "poll"
      )
    } else {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(46.dp)
          .liquidBlueGlowCircle()
          .pointerInput(tap, toggle) {
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = false)
              var upAt = down.uptimeMillis
              while (true) {
                val ev = awaitPointerEvent()
                if (ev.changes.none { it.pressed }) { upAt = ev.changes.first().uptimeMillis; break }
                ev.changes.forEach { if (it.pressed) it.consume() }
              }
              if (upAt - down.uptimeMillis >= 400L) toggle() else tap()
            }
          }
      ) {
        if (polling && orbAction == "poll") {
          CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
          Image(
            painter = painterResource(glyph),
            contentDescription = label,
            colorFilter = ColorFilter.tint(Color.White),
            modifier = Modifier.size(22.dp)
          )
        }
      }
    }
  }
}

private val OrbPlanetFill = Color(0xFF141A24)
private val OrbRim = Color(0x33FFFFFF)

/** Two-dot page indicator kept out of the way under the orb edge — small and dim. */
@Composable
@Suppress("unused")
private fun PagerDots(current: Int) {
  Row(
    horizontalArrangement = Arrangement.Center,
    modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
  ) {
    repeat(2) { i ->
      Box(
        modifier = Modifier
          .padding(2.dp)
          .size(if (i == current) 7.dp else 5.dp)
          .background(
            if (i == current) GlassColors.AccentCyan else Color(0x40FFFFFF),
            CircleShape
          )
      )
    }
  }
}
