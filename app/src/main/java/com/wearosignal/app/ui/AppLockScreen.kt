// SPDX-License-Identifier: AGPL-3.0-only
// This file is part of a Signal Wear OS fork (modified version of wearosignal by Cristian Camilo / Signal Factory).
// See FORK.md for the full modification notice.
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.wearosignal.app.AppDeps
import kotlinx.coroutines.launch

/** Process-lifetime unlock latch: the app re-locks whenever it leaves the foreground. */
object AppLock {
  @Volatile var unlocked: Boolean = false
}

/** 4x3 glass keypad. onSubmit receives the entered string when the user presses OK. */
@Composable
fun PinPad(
  onSubmit: (String) -> Unit,
  maxLength: Int = 8,
  prompt: String = "Enter PIN",
  error: String? = null,
  onForgot: (() -> Unit)? = null
) {
  val account = AppDeps.account
  var entry by remember { mutableStateOf("") }
  var localError by remember { mutableStateOf<String?>(null) }
  val shown = error ?: localError
  val lockUntil = account.pinLockUntil
  val lockedOut = lockUntil > System.currentTimeMillis()

  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp),
    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
  ) {
    Text(
      text = prompt,
      style = MaterialTheme.typography.body2,
      color = GlassColors.TextSecondary,
      textAlign = TextAlign.Center
    )
    // Dot indicators
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      repeat(maxLength) { i ->
        Box(
          modifier = Modifier
            .size(9.dp)
            .padding(1.dp)
            .background(
              if (i < entry.length) GlassColors.AccentCyan else Color(0x33FFFFFF),
              CircleShape
            )
        )
      }
    }
    if (shown != null) {
      Text(
        text = shown,
        style = MaterialTheme.typography.caption2,
        color = Color(0xFFFF8A8A),
        textAlign = TextAlign.Center
      )
    } else if (lockedOut) {
      Text(
        text = "Too many tries — wait",
        style = MaterialTheme.typography.caption2,
        color = Color(0xFFFF8A8A),
        textAlign = TextAlign.Center
      )
    }
    listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9")).forEach { row ->
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        row.forEach { d ->
          KeyButton(d) {
            if (!lockedOut && entry.length < maxLength) {
              localError = null
              entry += d
            }
          }
        }
      }
    }
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      KeyButton("\u231B") { if (entry.isNotEmpty()) entry = entry.dropLast(1) } // ⌫
      KeyButton("OK", accent = true) {
        if (lockedOut) return@KeyButton
        if (entry.length < 4) {
          localError = "4–8 digits"
        } else {
          onSubmit(entry)
          entry = ""
        }
      }
      if (onForgot != null) {
        KeyButton("?") { onForgot() }
      } else {
        Box(modifier = Modifier.size(40.dp))
      }
    }
  }
}

@Composable
private fun KeyButton(label: String, accent: Boolean = false, onClick: () -> Unit) {
  Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier
      .size(40.dp)
      .background(
        if (accent) Color(0xFF123A44) else Color(0xFF1A1D22),
        CircleShape
      )
      .clickable(onClick = onClick)
  ) {
    Text(
      text = label,
      color = if (accent) GlassColors.AccentCyan else Color.White,
      fontSize = 16.sp,
      fontWeight = FontWeight.Bold
    )
  }
}

/** Cold-start / re-entry lock screen. Unlocks the process latch on success. */
@Composable
fun AppLockScreen(onUnlock: () -> Unit, onWiped: () -> Unit) {
  val scope = rememberCoroutineScope()
  val context = androidx.compose.ui.platform.LocalContext.current
  var error by remember { mutableStateOf<String?>(null) }
  var showForgot by remember { mutableStateOf(false) }
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(3.dp),
    modifier = Modifier.fillMaxSize().background(Color.Black).padding(vertical = 4.dp)
  ) {
    Text("\uD83D\uDD12", fontSize = 16.sp) // 🔒
    PinPad(
      prompt = "Signal Wear OS is locked",
      error = error,
      onForgot = { showForgot = !showForgot },
      onSubmit = { pin ->
        error = if (AppDeps.account.checkPin(pin)) {
          AppLock.unlocked = true
          onUnlock()
          null
        } else {
          "Wrong PIN"
        }
      }
    )
    if (showForgot) {
      Text(
        text = "Forgetting wipes all messages and re-pairs.",
        style = MaterialTheme.typography.caption3,
        color = GlassColors.TextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 16.dp)
      )
      KeyButton("Wipe", accent = true, onClick = {
        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
          AppDeps.clearAllLocalData(context)
          onWiped()
        }
      })
    }
  }
}
