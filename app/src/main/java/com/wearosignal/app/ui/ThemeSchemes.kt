package com.wearosignal.app.ui

import android.content.res.Configuration
import androidx.compose.ui.graphics.Color
import java.util.Calendar

/**
 * swo.33 — the theme system (owner: "i like the theming idea. i want more than just
 * light and dark"). Every screen paints from the live GlassColors token object; a
 * Scheme is just a full assignment of those tokens, and SwoTheme applies the active
 * scheme before the tree composes. Default is MIDNIGHT = the exact palette of every
 * build before this slice, so installing this changes nothing until the wearer picks
 * a theme in Settings → Appearance.
 *
 * - MIDNIGHT  — liquid glass dark-blue (the shipped look)
 * - DAYLIGHT  — frosted white glass, dark ink, blue accents (outdoor / always-bright)
 * - AMOLED    — true-black everything: no blue tint in the glass, near-invisible rims
 * - AUTO      — follows the system dark-mode setting (Wear day/night), midnight fallback
 */
enum class SwoThemeMode(val id: String) {
  Midnight("midnight"), Daylight("daylight"), AmoLED("amoled"), Auto("auto");
  companion object { fun fromId(id: String?): SwoThemeMode = entries.firstOrNull { it.id == id } ?: Midnight }
}

class Scheme(
  val AccentCyan: Color,
  val AccentBlue: Color,
  val AccentDeepBlue: Color,
  val GlassTop: Color,
  val GlassBottom: Color,
  val PinnedGlassTop: Color,
  val PinnedGlassBottom: Color,
  val RimTop: Color,
  val RimBottom: Color,
  val TextSecondary: Color,
  val BubbleIncoming: Color,
  val BubbleOutgoing: Color,
  val Stamp: Color,
  val WindowTop: Color,
  val WindowBottom: Color,
  val SwitchOffTrack: Color,
  val SwitchOffTrack2: Color,
  val AccentGlow: Color,
  val BubbleIncomingText: Color,
  val BubbleText: Color,
  /** Primary text ink (also drives MaterialTheme onBackground/onSurface). */
  val Ink: Color,
  /** Slightly softer ink for previews/subtitles painted on the canvas. */
  val InkMuted: Color,
  val IsLight: Boolean,
)

/** swo.33: bridge the scheme into the Wear Material theme so every stock component
 *  (Text defaults, ScreenScaffold surfaces, TimeText, selection tints) repaints too —
 *  patching only our own tokens left the system layer frozen in dark. */
fun Scheme.wearColors(): androidx.wear.compose.material.Colors =
  androidx.wear.compose.material.Colors(
    primary = AccentBlue,
    primaryVariant = AccentDeepBlue,
    secondary = AccentCyan,
    secondaryVariant = AccentCyan,
    background = WindowBottom,
    onBackground = Ink,
    surface = GlassTop,
    onSurface = Ink,
    onSurfaceVariant = TextSecondary,
    error = androidx.compose.ui.graphics.Color(0xFFEF5350),
    onPrimary = androidx.compose.ui.graphics.Color.White,
    onSecondary = androidx.compose.ui.graphics.Color.White,
  )

/** swo.33: bumped whenever the wearer flips a theme; the MainActivity root reads it
 *  so the whole tree recomposes and repaints from the reassigned GlassColors. */
object SwoThemeState {
  val revision = androidx.compose.runtime.mutableIntStateOf(0)
  fun refresh() { revision.intValue++ }
}

val MidnightScheme = Scheme(
  AccentCyan = Color(0xFF38BDF8), AccentBlue = Color(0xFF0EA5E9), AccentDeepBlue = Color(0xFF0369A1),
  GlassTop = Color(0xD91A2234), GlassBottom = Color(0xB80E1320),
  PinnedGlassTop = Color(0xE01D2A44), PinnedGlassBottom = Color(0xC2111A2E),
  RimTop = Color(0x4DFFFFFF), RimBottom = Color(0x14FFFFFF),
  TextSecondary = Color(0xFF9FB0CE),
  BubbleIncoming = Color(0xFF1A1D22), BubbleOutgoing = Color(0xFF1E2A44),
  Stamp = Color(0xFF7A9CC6),
  WindowTop = Color(0xFF0E1729), WindowBottom = Color(0xFF000000),
  SwitchOffTrack = Color(0xFF2B3242), SwitchOffTrack2 = Color(0xFF1F2533),
  AccentGlow = Color(0xFF0284C7),
  BubbleIncomingText = Color(0xFFE9EEF7), BubbleText = Color(0xFFFFFFFF),
  Ink = Color(0xFFE9EEF7), InkMuted = Color(0xFFD6E0F5), IsLight = false,
)

val DaylightScheme = Scheme(
  AccentCyan = Color(0xFF0284C7), AccentBlue = Color(0xFF0369A1), AccentDeepBlue = Color(0xFF075985),
  GlassTop = Color(0xF2F5F9FE), GlassBottom = Color(0xDCE7EEF7),
  PinnedGlassTop = Color(0xFFFFFFFF), PinnedGlassBottom = Color(0xEAF2F6FB),
  RimTop = Color(0x33243E59), RimBottom = Color(0x14243E59),
  TextSecondary = Color(0xFF4A576B),
  BubbleIncoming = Color(0xFFE7EDF5), BubbleOutgoing = Color(0xFF1E3A8A),
  Stamp = Color(0xFF3B6EA5),
  WindowTop = Color(0xFFDDE6F2), WindowBottom = Color(0xFFCBD8EA),
  SwitchOffTrack = Color(0xFFB9C6D8), SwitchOffTrack2 = Color(0xFF9FB2CB),
  AccentGlow = Color(0xFF0284C7),
  BubbleIncomingText = Color(0xFF101828), BubbleText = Color(0xFFFFFFFF),
  Ink = Color(0xFF0F1722), InkMuted = Color(0xFF44516B), IsLight = true,
)

val AmoLEDscheme = Scheme(
  AccentCyan = Color(0xFF38BDF8), AccentBlue = Color(0xFF0EA5E9), AccentDeepBlue = Color(0xFF0369A1),
  GlassTop = Color(0xF205070C), GlassBottom = Color(0xF2020305),
  PinnedGlassTop = Color(0xFF080B12), PinnedGlassBottom = Color(0xFF04060A),
  RimTop = Color(0x2AFFFFFF), RimBottom = Color(0x0FFFFFFF),
  TextSecondary = Color(0xFF8A97AD),
  BubbleIncoming = Color(0xFF0B0D10), BubbleOutgoing = Color(0xFF101A30),
  Stamp = Color(0xFF6C8AB8),
  WindowTop = Color(0xFF000000), WindowBottom = Color(0xFF000000),
  SwitchOffTrack = Color(0xFF171C26), SwitchOffTrack2 = Color(0xFF0B0E14),
  AccentGlow = Color(0xFF0284C7),
  BubbleIncomingText = Color(0xFFE6EBF5), BubbleText = Color(0xFFFFFFFF),
  Ink = Color(0xFFE6EBF5), InkMuted = Color(0xFFD6E0F5), IsLight = false,
)

fun schemeFor(mode: SwoThemeMode, uiNightMode: Int): Scheme = when (mode) {
  SwoThemeMode.Midnight -> MidnightScheme
  SwoThemeMode.Daylight -> DaylightScheme
  SwoThemeMode.AmoLED -> AmoLEDscheme
  SwoThemeMode.Auto ->
    // Follow the system day/night setting where the watch exposes it; otherwise fall
    // back to a simple astronomical heuristic (light 07:00–19:00).
    when (uiNightMode and Configuration.UI_MODE_NIGHT_MASK) {
      Configuration.UI_MODE_NIGHT_NO -> DaylightScheme
      Configuration.UI_MODE_NIGHT_YES -> MidnightScheme
      else -> {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (h in 7..18) DaylightScheme else MidnightScheme
      }
    }
}
