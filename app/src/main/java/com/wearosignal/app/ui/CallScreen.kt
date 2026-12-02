package com.wearosignal.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.wearosignal.app.AppDeps
import com.wearosignal.app.R
import com.wearosignal.app.call.CallEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Live call screen (swo.15). The watch is the whole phone here: it dials, it rings,
 * it answers — standalone, no bridge. Outgoing shows 'Calling…', incoming shows the
 * caller with Answer / Decline, connected shows the running timer with mute.
 *
 * The screen also drives the receive lane: while a call is in flight we drain the
 * envelope queue every 2.5s so signaling (and offer expiry!) never waits on the
 * 45s foreground poll.
 */
@Composable
fun CallScreen(peer: String, title: String, onEnd: () -> Unit) {
  val context = LocalContext.current
  val state by CallEngine.latest.collectAsState()

  // Dial on entry (idempotent while a call for this peer is up).
  LaunchedEffect(peer) {
    if (!CallEngine.latest.value.active) CallEngine.placeCall(context, peer, title)
  }

  // Fast signaling lane while active; once the engine tears the call down, leave.
  LaunchedEffect(Unit) {
    var sawActive = false
    while (true) {
      val st = CallEngine.latest.value
      if (st.active) {
        sawActive = true
        withContext(Dispatchers.IO) { runCatching { AppDeps.retriever.drainQueue() } }
        delay(2500)
      } else {
        if (sawActive) break
        delay(400)
      }
    }
    onEnd()
  }

  // Connection timer.
  var elapsed by remember { mutableLongStateOf(0L) }
  LaunchedEffect(state.connected) {
    while (state.connected) {
      elapsed = android.os.SystemClock.elapsedRealtime() - state.connectedAtElapsedRealtime
      delay(1000)
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFF0A0F1A)),
    contentAlignment = Alignment.Center
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.padding(horizontal = 16.dp)
    ) {
      Avatar(name = title, colorKey = title, avatarKey = title, size = 52.dp)
      Text(
        text = when {
          !state.active -> state.note ?: stringResource(R.string.call_ended)
          !state.outgoing && !state.connected -> stringResource(R.string.call_incoming_title) + "\n" + title
          state.connected -> "%s\n%01d:%02d".format(title, elapsed / 60000, (elapsed % 60000) / 1000)
          else -> stringResource(R.string.call_calling, title)
        },
        style = MaterialTheme.typography.title3.copy(fontWeight = FontWeight.SemiBold),
        color = Color.White,
        textAlign = TextAlign.Center
      )

      if (state.active && !state.outgoing && !state.connected) {
        // Incoming: answer / decline.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Button(
            onClick = { CallEngine.answer(context) },
            colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFF12331F), contentColor = Color(0xFF7DD894)),
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth(0.45f)
          ) { Text(stringResource(R.string.call_answer), fontSize = 13.sp) }
          Button(
            onClick = { CallEngine.decline() },
            colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFF3A1418), contentColor = Color(0xFFFF8A80)),
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth(0.45f)
          ) { Text(stringResource(R.string.call_decline), fontSize = 13.sp) }
        }
      } else if (state.active) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          if (state.connected) {
            Button(
              onClick = { CallEngine.setMuted(!state.muted) },
              colors = ButtonDefaults.buttonColors(
                backgroundColor = if (state.muted) Color(0xFF3A3018) else Color(0xFF1A1D22),
                contentColor = if (state.muted) Color(0xFFFFD87A) else Color(0xFFBFC6D1)
              ),
              shape = RoundedCornerShape(50),
              modifier = Modifier.fillMaxWidth(0.45f)
            ) { Text(stringResource(if (state.muted) R.string.call_unmute else R.string.call_mute), fontSize = 13.sp) }
          }
          Button(
            onClick = { CallEngine.hangup() },
            colors = ButtonDefaults.buttonColors(backgroundColor = Color(0xFF3A1418), contentColor = Color(0xFFFF8A80)),
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth(if (state.connected) 0.45f else 0.7f)
          ) { Text(stringResource(R.string.call_end), fontSize = 14.sp) }
        }
      }
    }
  }
}
