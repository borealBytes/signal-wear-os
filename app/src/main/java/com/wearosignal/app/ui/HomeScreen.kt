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
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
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
import androidx.compose.ui.unit.dp
import com.wearosignal.app.R
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

/**
 * The single-orb home (fork redesign, modelled on Hermes Wear OS): exactly two screens —
 * the conversation list (page 0) and the open thread (page 1) — joined by left/right swipe,
 * with ONE floating orb above both. The physical back button LOOPS the pair (Hermes'
 * "the app shouldn't quit unless I hit the home button" doctrine). The orb is PAGE-AWARE,
 * one glyph per screen: on the list it is FIND PEOPLE (tap = new-conversation/user search
 * — a fresh watch has no threads, so the gear alone stranded owners pre-swo.10); on the
 * thread it is a keyboard (tap = type into the open chat; voice-note lane lives on the
 * bubble). HOLDING the orb (>=400 ms) fans out the remaining lanes as PLANETS — Settings
 * and Talk — on an arc above it; tapping a planet fires it and folds the fan, tapping the
 * orb while fanned just folds. Sync needs no button: opening a chat or the app auto-polls,
 * and notifications push.
 */
@Composable
fun HomeScreen(
  pagerState: PagerState,
  orbStyle: String,
  orbPosition: String,
  onOpenKeyboard: () -> Unit,
  onOpenTalk: () -> Unit,
  onOpenSettings: () -> Unit,
  onNewConversation: () -> Unit,
  onCallFromThread: () -> Unit,
  listPage: @Composable () -> Unit,
  threadPage: @Composable () -> Unit
) {
  val scope = rememberCoroutineScope()

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Brush.radialGradient(colors = listOf(GlassColors.WindowTop, GlassColors.WindowBottom)))
  ) {
    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
      Box(modifier = Modifier.fillMaxSize().onPreviewKeyEvent { e ->
        android.util.Log.d("SwoKeys", "home key: ${e.key} type=${e.type}")
        false
      }) {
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
      orbPosition = orbPosition,
      isThread = pagerState.currentPage == 1,
      onOpenSettings = onOpenSettings,
      onOpenKeyboard = onOpenKeyboard,
      onOpenTalk = onOpenTalk,
      onNewConversation = onNewConversation,
      onCallFromThread = onCallFromThread
    )
  }
}

/** One planet of the fan: a glyph, its a11y label, and what its tap fires. */
private class Planet(val glyphRes: Int, val labelRes: Int, val fire: () -> Unit)

/**
 * The one orb. Page decides the glyph and tap; hold fans the planets. The fan opens
 * skyward and leans toward screen-middle for corner-docked orbs so nothing clips.
 */
@Composable
private fun HomeOrb(
  modifier: Modifier,
  orbStyle: String,
  orbPosition: String,
  isThread: Boolean,
  onOpenSettings: () -> Unit,
  onOpenKeyboard: () -> Unit,
  onOpenTalk: () -> Unit,
  onNewConversation: () -> Unit,
  onCallFromThread: () -> Unit
) {
  var expanded by remember { mutableStateOf(false) }
  // The list page leads with FIND PEOPLE: a fresh watch has no threads (history lives on
  // the phone until you pull it), so an orb that only opens Settings strands the owner —
  // tap starts a new conversation (user search), holding fans the gear (owner ruling
  // 2026-11-30). The thread page keeps the swo.7 ruling: keyboard tap, gear+mic fan.
  val glyph = if (isThread) R.drawable.ic_keyboard else R.drawable.ic_person_add
  val label = stringResource(
    if (isThread) R.string.main_button_action_keyboard else R.string.orb_add_user
  )
  val fire: () -> Unit = if (isThread) onOpenKeyboard else onNewConversation
  val tap: () -> Unit = { if (expanded) expanded = false else fire() }
  val toggle: () -> Unit = { expanded = !expanded }

  val planets = if (isThread) listOf(
    Planet(R.drawable.ic_settings, R.string.conversations_settings, onOpenSettings),
    Planet(R.drawable.ic_mic, R.string.main_button_action_talk, onOpenTalk),
    // The thread fan grows a CALL planet (swo.13, owner ruling): hold-armed dial lives on
    // the list cards; the orb's planet is for the person you are already looking at.
    Planet(R.drawable.ic_call, R.string.orb_call, onCallFromThread)
  ) else listOf(
    Planet(R.drawable.ic_settings, R.string.conversations_settings, onOpenSettings),
    Planet(R.drawable.ic_mic, R.string.main_button_action_talk, onOpenTalk)
  )
  val angles = when (orbPosition) {
    "bottom-left" -> if (isThread) listOf(118.0, 80.0, 42.0) else listOf(100.0, 45.0)
    "bottom-right" -> if (isThread) listOf(138.0, 100.0, 62.0) else listOf(135.0, 80.0)
    else -> if (isThread) listOf(138.0, 90.0, 42.0) else listOf(130.0, 50.0)
  }
  val orbit = 54.dp
  val planetSize = 34.dp
  val topLeftFix = (46.dp - planetSize) / 2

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
    if (com.wearosignal.app.AppDeps.dialOpen.value || com.wearosignal.app.AppDeps.chatMenuOpen.value) {
      // swo.22: the reply orb steps aside entirely while a reaction dial is open — its
      // glyph sat under the bottom planet (owner vision QA). Both orb styles honor it.
    } else if (orbStyle == "orb") {
      OrbButton(
        glyphRes = glyph,
        contentDescription = label,
        onTap = tap,
        onLongPress = toggle
      )
    } else if (!com.wearosignal.app.AppDeps.dialOpen.value) {
      // (swo.22: hidden entirely while a reaction dial is open, so its bottom planet is clean)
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