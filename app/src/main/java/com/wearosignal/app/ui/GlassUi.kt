package com.wearosignal.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text

/**
 * Live surface tokens. swo.33: these were fixed constants; they are now a mutable
 * palette that SwoTheme (MainActivity root) reassigns wholesale from the active
 * Scheme — so every screen repaints on a theme change with zero call-site churn.
 * Defaults are the original MIDNIGHT values: untouched unless a theme is picked.
 */
object GlassColors {
  var AccentCyan = Color(0xFF38BDF8)
  var AccentBlue = Color(0xFF0EA5E9)
  var AccentDeepBlue = Color(0xFF0369A1)
  var AccentGlow = Color(0xFF0284C7)
  var GlassTop = Color(0xD91A2234)
  var GlassBottom = Color(0xB80E1320)
  var PinnedGlassTop = Color(0xE01D2A44)
  var PinnedGlassBottom = Color(0xC2111A2E)
  var RimTop = Color(0x4DFFFFFF)
  var RimBottom = Color(0x14FFFFFF)
  var TextSecondary = Color(0xFF9FB0CE)
  var BubbleIncoming = Color(0xFF1A1D22)
  var BubbleOutgoing = Color(0xFF1E2A44)
  var Stamp = Color(0xFF7A9CC6)
  var WindowTop = Color(0xFF0E1729)
  var WindowBottom = Color(0xFF000000)
  var SwitchOffTrack = Color(0xFF2B3242)
  var SwitchOffTrack2 = Color(0xFF1F2533)
  var BubbleIncomingText = Color(0xFFE9EEF7)
  var BubbleText = Color(0xFFFFFFFF)
  var Ink = Color(0xFFE9EEF7)
  var InkMuted = Color(0xFFD6E0F5)

  fun applyTheme(s: Scheme) {
    AccentCyan = s.AccentCyan; AccentBlue = s.AccentBlue; AccentDeepBlue = s.AccentDeepBlue
    AccentGlow = s.AccentGlow
    GlassTop = s.GlassTop; GlassBottom = s.GlassBottom
    PinnedGlassTop = s.PinnedGlassTop; PinnedGlassBottom = s.PinnedGlassBottom
    RimTop = s.RimTop; RimBottom = s.RimBottom
    TextSecondary = s.TextSecondary
    BubbleIncoming = s.BubbleIncoming; BubbleOutgoing = s.BubbleOutgoing
    Stamp = s.Stamp
    WindowTop = s.WindowTop; WindowBottom = s.WindowBottom
    SwitchOffTrack = s.SwitchOffTrack; SwitchOffTrack2 = s.SwitchOffTrack2
    BubbleIncomingText = s.BubbleIncomingText; BubbleText = s.BubbleText
    Ink = s.Ink; InkMuted = s.InkMuted
  }
}

fun Modifier.liquidGlassSurface(
  shape: Shape = RoundedCornerShape(22.dp),
  pinned: Boolean = false
): Modifier = this
  .clip(shape)
  .background(
    Brush.verticalGradient(
      if (pinned) listOf(GlassColors.PinnedGlassTop, GlassColors.PinnedGlassBottom)
      else listOf(GlassColors.GlassTop, GlassColors.GlassBottom)
    )
  )
  .border(
    width = 1.dp,
    brush = Brush.verticalGradient(listOf(GlassColors.RimTop, GlassColors.RimBottom)),
    shape = shape
  )

fun Modifier.liquidBlueGlowCircle(): Modifier = this
  .clip(CircleShape)
  .background(
    Brush.radialGradient(
      colors = listOf(Color(0xFF38BDF8), Color(0xFF0284C7), Color(0xCC075985))
    )
  )
  .border(
    width = 1.2.dp,
    brush = Brush.verticalGradient(listOf(Color(0x88E0F2FE), Color(0x2238BDF8))),
    shape = CircleShape
  )

/** Compact glowing cyan-blue toggle pill matching modern Wear OS glass settings. */
@Composable
fun GlassSwitchPill(
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  width: Dp = 44.dp,
  height: Dp = 24.dp
) {
  val trackBrush = if (checked) {
    Brush.horizontalGradient(listOf(GlassColors.AccentGlow, GlassColors.AccentCyan))
  } else {
    Brush.horizontalGradient(listOf(GlassColors.SwitchOffTrack, GlassColors.SwitchOffTrack2))
  }
  Box(
    modifier = Modifier
      .size(width = width, height = height)
      .clip(CircleShape)
      .background(trackBrush)
      .border(1.dp, if (checked) Color(0x66BAE6FD) else Color(0x26FFFFFF), CircleShape)
      .clickable { onCheckedChange(!checked) }
      .padding(3.dp),
    contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
  ) {
    Box(
      modifier = Modifier
        .size(height - 6.dp)
        .clip(CircleShape)
        .background(Color.White)
    )
  }
}

/** Shared frosted Liquid Glass toggle card used in Global Settings and Per-Chat Settings. */
@Composable
fun GlassToggleCard(
  title: String,
  subtitle: String? = null,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    modifier = Modifier
      .fillMaxWidth(0.94f)
      .padding(vertical = 3.dp)
      .liquidGlassSurface(shape = RoundedCornerShape(24.dp))
      .clickable { onCheckedChange(!checked) }
      .padding(horizontal = 14.dp, vertical = 10.dp)
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.caption1.copy(fontWeight = FontWeight.Bold),
      color = Color.White,
      textAlign = TextAlign.Center,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis
    )
    Spacer(modifier = Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
      GlassSwitchPill(checked = checked, onCheckedChange = onCheckedChange)
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = if (checked) "On" else "Off",
        style = MaterialTheme.typography.caption2.copy(fontWeight = FontWeight.SemiBold),
        color = if (checked) GlassColors.AccentCyan else GlassColors.TextSecondary
      )
    }
    if (!subtitle.isNullOrEmpty()) {
      Spacer(modifier = Modifier.height(3.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.caption3,
        color = GlassColors.TextSecondary,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}

/** Short relative timestamp like "4m", "2h", "3d" for frosted chat cards. */
fun formatShortAge(timestampMs: Long): String {
  val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(0L)
  return when {
    diffSec < 60 -> "1m"
    diffSec < 3600 -> "${diffSec / 60}m"
    diffSec < 86400 -> "${diffSec / 3600}h"
    // swo.26 (owner: "2-year window ... on both the info or user screen and on the chat
    // screen"): the formatter used to stop at raw days — 400d, 900d forever. Now it walks
    // d → w → mo → y through a two-year horizon, the same ladder Signal mobile uses.
    diffSec < 7 * 86400 -> "${diffSec / 86400}d"
    diffSec < 30 * 86400 -> "${diffSec / (7 * 86400)}w"
    diffSec < 365 * 86400 -> "${diffSec / (30 * 86400)}mo"
    diffSec < 730 * 86400 -> "${diffSec / (365 * 86400)}y"
    else -> "2y+"
  }
}
