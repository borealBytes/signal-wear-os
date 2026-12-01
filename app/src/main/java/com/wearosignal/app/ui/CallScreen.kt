package com.wearosignal.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.ButtonDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.wearosignal.app.R

/**
 * Outgoing-call screen (swo.13 UI half). The ringrtc voice ENGINE is the next milestone
 * (swo.14): this screen states that honestly rather than pretending to dial, and the
 * hold gesture that got us here already behaves exactly as it will when media lands.
 */
@Composable
fun CallScreen(title: String, onEnd: () -> Unit) {
  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(Color(0xFF0A0F1A)),
    contentAlignment = Alignment.Center
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
      modifier = Modifier.padding(horizontal = 20.dp)
    ) {
      Avatar(name = title, colorKey = title, avatarKey = title, size = 56.dp)
      Text(
        text = stringResource(R.string.call_calling, title),
        style = MaterialTheme.typography.title3.copy(fontWeight = FontWeight.SemiBold),
        color = Color.White,
        textAlign = TextAlign.Center
      )
      Text(
        text = stringResource(R.string.call_engine_soon),
        style = MaterialTheme.typography.caption3,
        color = GlassColors.TextSecondary,
        textAlign = TextAlign.Center
      )
      Button(
        onClick = onEnd,
        colors = ButtonDefaults.buttonColors(
          backgroundColor = Color(0xFF3A1418),
          contentColor = Color(0xFFFF8A80)
        ),
        shape = RoundedCornerShape(50),
        modifier = Modifier.fillMaxWidth(0.7f)
      ) {
        Text(stringResource(R.string.call_end), fontSize = 14.sp)
      }
    }
  }
}
