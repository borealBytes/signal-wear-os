package com.wearosignal.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import androidx.compose.ui.platform.LocalContext
import org.signal.libsignal.net.RequestResult
import org.signal.libsignal.usernames.BaseUsernameException
import org.signal.libsignal.usernames.Username

/**
 * Add a person by Signal username (swo.13). Username lookup became unauthenticated with the
 * 2025 key-transparency redesign — Signal-Android's UsernameApi hashes the name client-side
 * and asks the unauthenticated chat connection — so the watch needs NO special credentials
 * and NO re-pairing for this lane. Accepts `name` or `name.12`; leading @ is tolerated.
 */
@Composable
fun UsernameScreen(onPick: (ContactDirectory.Entry) -> Unit, onCancel: () -> Unit) {
  var text by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }
  var status by remember { mutableStateOf<String?>(null) }
  var submitted by remember { mutableStateOf(false) }
  val context = LocalContext.current
  val focus = remember { FocusRequester() }
  val keyboard = LocalSoftwareKeyboardController.current
  val scope = rememberCoroutineScope()

  DisposableEffect(Unit) {
    focus.requestFocus()
    onDispose { if (!submitted) onCancel() }
  }

  fun submit() {
    val raw = text.trim().removePrefix("@")
    if (raw.isEmpty() || busy) return
    busy = true
    status = null
    scope.launch {
      val outcome = withContext(Dispatchers.IO) { lookupUds(raw) }
      busy = false
      when (outcome) {
        is UdsLookupResult.Found -> {
          submitted = true
          keyboard?.hide()
          onPick(ContactDirectory.Entry(outcome.displayName, "@" + raw.lowercase(), outcome.aci))
        }
        UdsLookupResult.NotFound -> status = "\u2717 " + context.getString(R.string.username_not_found, raw)
        UdsLookupResult.Invalid -> status = "\u2717 " + context.getString(R.string.username_invalid)
        is UdsLookupResult.Failure -> status = "\u26A0 ${outcome.message}"
      }
    }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 18.dp),
    contentAlignment = Alignment.Center
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        text = stringResource(R.string.username_title),
        style = MaterialTheme.typography.caption2,
        color = GlassColors.TextSecondary,
        maxLines = 1,
        modifier = Modifier.padding(bottom = 8.dp)
      )
      BasicTextField(
        value = text,
        onValueChange = { text = it; status = null },
        singleLine = true,
        textStyle = TextStyle(color = MaterialTheme.colors.onSurface, fontSize = 17.sp),
        cursorBrush = SolidColor(MaterialTheme.colors.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { submit() }),
        decorationBox = { inner ->
          Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
              .fillMaxWidth()
              .background(Color(0xFF141A24), RoundedCornerShape(20.dp))
              .padding(horizontal = 14.dp, vertical = 10.dp)
          ) {
            if (text.isEmpty()) {
              Text(
                stringResource(R.string.username_hint),
                style = MaterialTheme.typography.body2,
                color = Color(0xFF6E7B94)
              )
            }
            inner()
          }
        },
        modifier = Modifier.fillMaxWidth().focusRequester(focus).shotBlur("username")
      )
      Text(
        text = status?.toString() ?: "  ",
        style = MaterialTheme.typography.caption3,
        color = if (status != null) MaterialTheme.colors.error else Color.Transparent,
        textAlign = TextAlign.Center,
        maxLines = 2,
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        HoldRoundButton(
          enabled = !busy,
          label = if (busy) "\u2026" else "\u2713",
          tint = GlassColors.AccentCyan,
          onClick = { submit() }
        )
      }
    }
  }
}

/** Small shared round action button (username screen's GO key). */
@Composable
private fun HoldRoundButton(enabled: Boolean, label: String, tint: Color, onClick: () -> Unit) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(48.dp)
      .background(if (enabled) Color(0xFF141A24) else Color(0xFF0C1016), CircleShape)
      .clickable(enabled = enabled, onClick = onClick)
  ) {
    Text(
      text = label,
      fontSize = 18.sp,
      fontWeight = FontWeight.Medium,
      color = if (enabled) tint else GlassColors.TextSecondary
    )
  }
}

/** Unauthenticated username lookup (2025 key-transparency UDS) via the lib's UdsApi. */
private suspend fun lookupUds(raw: String): UdsLookupResult {
  val username = try {
    Username(raw.lowercase())
  } catch (e: BaseUsernameException) {
    return UdsLookupResult.Invalid
  }
  return when (val r = com.wearosignal.app.AppDeps.net.udsApi.getAciByUsername(username)) {
    is RequestResult.Success -> {
      val aci = r.result?.toString()
      if (aci == null) UdsLookupResult.NotFound
      else {
        ContactDirectory.noteUsername(aci, raw.lowercase())
        UdsLookupResult.Found(aci, "@" + raw.lowercase())
      }
    }
    is RequestResult.RetryableNetworkError -> UdsLookupResult.Failure("Network error")
    is RequestResult.ApplicationError -> UdsLookupResult.Failure(r.cause.message ?: "Lookup failed")
    is RequestResult.NonSuccess -> UdsLookupResult.Failure("Lookup failed")
  }
}

private sealed interface UdsLookupResult {
  data class Found(val aci: String, val displayName: String) : UdsLookupResult
  object NotFound : UdsLookupResult
  object Invalid : UdsLookupResult
  data class Failure(val message: String) : UdsLookupResult
}
