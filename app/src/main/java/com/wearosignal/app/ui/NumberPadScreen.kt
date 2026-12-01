package com.wearosignal.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.wearosignal.app.R
import com.wearosignal.app.contacts.ContactDirectory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Add a person by phone number (swo.13): a round-safe 12-key pad producing an E.164, resolved
 * against CDSI on-device. Usernames are NOT here — the UDS credentials a linked device needs for
 * username search don't ride this fork's pairing message yet, so the honest affordance is the
 * number, and the hint line says so.
 */
@Composable
fun NumberPadScreen(onPick: (ContactDirectory.Entry) -> Unit) {
  var digits by remember { mutableStateOf("+") }
  var busy by remember { mutableStateOf(false) }
  var status by remember { mutableStateOf<String?>(null) }
  val scope = rememberCoroutineScope()

  val candidate = digits.filter { it.isDigit() || it == '+' }
  val valid = Regex("""^\+[1-9]\d{5,14}$""").matches(candidate)

  fun submit() {
    if (busy || !valid) return
    busy = true
    status = null
    scope.launch {
      val result = withContext(Dispatchers.IO) { ContactDirectory.lookupNumber(candidate) }
      busy = false
      when (result) {
        is ContactDirectory.LookupResult.Found -> onPick(result.entry)
        ContactDirectory.LookupResult.NotRegistered ->
          status = "\u2717 No Signal on $candidate"
        is ContactDirectory.LookupResult.RateLimited ->
          status = "\u231B Rate limited, retry in ${result.retryAfterSeconds}s"
        is ContactDirectory.LookupResult.Failure ->
          status = "\u26A0 ${result.message}"
      }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 14.dp, vertical = 6.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = candidate,
        fontFamily = FontFamily.Monospace,
        fontSize = 20.sp,
        fontWeight = FontWeight.Medium,
        color = if (valid) MaterialTheme.colors.onSurface else GlassColors.TextSecondary,
        modifier = Modifier.shotBlur("number")
      )
      Text(
        text = if (status != null) status!! else stringResource(R.string.numberpad_hint),
        style = MaterialTheme.typography.caption3,
        color = if (status != null) MaterialTheme.colors.error else GlassColors.TextSecondary,
        textAlign = TextAlign.Center,
        maxLines = 2,
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
      )
      val keys = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("\u232B", "0", "\u2713")
      )
      keys.forEachIndexed { rowIdx, row ->
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.padding(vertical = 3.dp)
        ) {
          row.forEach { key ->
            val isAction = key == "\u232B" || key == "\u2713"
            val enabled = !busy && (key != "\u2713" || valid)
            Box(
              contentAlignment = Alignment.Center,
              modifier = Modifier
                .size(48.dp)
                .background(
                  if (key == "\u2713" && valid) MaterialTheme.colors.primary.copy(alpha = 0.25f)
                  else Color(0xFF141A24),
                  CircleShape
                )
                .clickable(enabled = enabled) {
                  when (key) {
                    "\u232B" -> if (digits.length > 1) { status = null; digits = digits.dropLast(1) }
                    "\u2713" -> submit()
                    else -> { status = null; if (digits.length < 16) digits += key }
                  }
                }.testTag("key-" + key)
            ) {
              Text(
                text = key,
                fontSize = 16.sp,
                color = if (enabled) MaterialTheme.colors.onSurface else GlassColors.TextSecondary
              )
            }
          }
        }
      }
    }
  }
}
