package com.wearosignal.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.wearosignal.app.messages.MessageRow

/**
 * The fork's own text-input surface — the fallback when Google's Wear remote-input
 * provider is absent. OneUI Wear (Galaxy Watch Ultra, owner crash 2026-11-30) does not
 * ship com.google.android.wearable.input, so every REMOTE_INPUT launch died with an
 * ActivityNotFoundException: no message could be typed on Samsung at all. This screen
 * uses the device IME (Samsung ships Latin) behind our glass pill, and serves every
 * input lane the remote-input helper used to: replies, new conversations, and the
 * emoji-picker "+" on the reaction dial.
 */

/** What the caller wants back. The host clears it after consuming. */
sealed interface InputRequest {
  /** Send this text to a conversation when submitted. */
  data class Reply(val peer: String, val isGroup: Boolean, val label: String) : InputRequest
  /** React to a message with the first emoji typed. */
  data class Reaction(val message: MessageRow) : InputRequest
}

@Composable
fun TypeScreen(
  request: InputRequest,
  onSubmit: (String) -> Unit,
  onCancel: () -> Unit
) {
  var text by remember { mutableStateOf("") }
  var submitted by remember { mutableStateOf(false) }
  val focus = remember { FocusRequester() }
  val keyboard = LocalSoftwareKeyboardController.current
  DisposableEffect(Unit) {
    focus.requestFocus()
    onDispose { if (!submitted) onCancel() }
  }
  fun submit() {
    val t = text.trim()
    if (t.isEmpty()) return
    submitted = true
    keyboard?.hide()
    onSubmit(t)
  }
  val label = when (request) {
    is InputRequest.Reply -> request.label
    is InputRequest.Reaction -> "React"
  }
  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 18.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = label,
        style = MaterialTheme.typography.caption2,
        color = GlassColors.TextSecondary,
        maxLines = 1,
        modifier = Modifier.padding(bottom = 8.dp)
      )
      BasicTextField(
        value = text,
        onValueChange = { text = it },
        singleLine = false,
        maxLines = 4,
        cursorBrush = SolidColor(GlassColors.AccentCyan),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { submit() }),
        textStyle = MaterialTheme.typography.body2.copy(color = Color.White),
        modifier = Modifier
          .fillMaxWidth()
          .background(Color(0xFF1A1D22), RoundedCornerShape(50))
          .padding(horizontal = 14.dp, vertical = 10.dp)
          .focusRequester(focus)
      ) { inner ->
        if (text.isEmpty()) {
          Text(
            text = if (request is InputRequest.Reaction) "Emoji…" else "Type a message…",
            style = MaterialTheme.typography.body2,
            color = GlassColors.TextSecondary.copy(alpha = 0.7f)
          )
        }
        inner()
      }
      Text(
        text = "Send",
        style = MaterialTheme.typography.button,
        color = Color.White,
        modifier = Modifier
          .padding(top = 12.dp)
          .background(GlassColors.AccentBlue, RoundedCornerShape(50))
          .clickable(onClick = { submit() })
          .padding(horizontal = 22.dp, vertical = 10.dp)
      )
    }
  }
}
