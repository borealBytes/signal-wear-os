package com.wearosignal.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.CircularProgressIndicator
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.wearosignal.app.R
import kotlinx.coroutines.launch

/**
 * The single-orb home (fork redesign, modelled on Hermes Wear OS): exactly two screens —
 * the conversation list (page 0) and the open thread (page 1) — joined by left/right swipe,
 * with ONE floating orb above both. The physical back button LOOPS the pair (Hermes'
 * "the app shouldn't quit unless I hit the home button" doctrine): back from the thread
 * lands on the list, back from the list swings to the thread. The orb glyph is the
 * configured tap action (Settings / Talk / Keyboard / Sync) and its position is a setting;
 * holding the orb (>=400 ms) opens the new-conversation picker on any action.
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
      androidx.compose.foundation.layout.PaddingValues(bottom = 10.dp)
    } else {
      androidx.compose.foundation.layout.PaddingValues(bottom = 10.dp, start = 22.dp, end = 22.dp)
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

/** The one orb, placed and wired per the two Main-button settings. */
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
  Box(modifier = modifier) {
    if (orbStyle == "orb") {
      OrbButton(
        glyphRes = glyph,
        contentDescription = label,
        onTap = fire,
        onLongPress = onNewConversation,
        showSpinner = polling && orbAction == "poll"
      )
    } else {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .size(46.dp)
          .liquidBlueGlowCircle()
          .pointerInput(fire, onNewConversation) {
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = false)
              var upAt = down.uptimeMillis
              while (true) {
                val ev = awaitPointerEvent()
                if (ev.changes.none { it.pressed }) { upAt = ev.changes.first().uptimeMillis; break }
                ev.changes.forEach { if (it.pressed) it.consume() }
              }
              if (upAt - down.uptimeMillis >= 400L) onNewConversation() else fire()
            }
          }
      ) {
        if (polling && orbAction == "poll") {
          CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
          androidx.compose.foundation.Image(
            painter = painterResource(glyph),
            contentDescription = label,
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White),
            modifier = Modifier.size(22.dp)
          )
        }
      }
    }
  }
}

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
