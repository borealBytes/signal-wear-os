package com.wearosignal.app.ui

import android.graphics.Rect
import android.view.View
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect as GRect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * The screenshot-privacy registry (demo pipeline, like hermes-wearos' circle-shot discipline but
 * done ON-DEVICE so an exported PNG can never carry unblurred pixels).
 *
 * Privacy-sensitive composables mark themselves with [shotBlur]; their window-space bounds land in
 * [regions] keyed by a classified id (`name:`, `body:`, `phone:`, `av:`, `attach:`, `own:`,
 * `ownname:`, `ownprev:`). The debug DevShotReceiver captures the window, mosaics the id classes
 * the chosen mode requires (downsample + block upsample — the mosaic is pixel destruction, not an
 * overlay, so a shipped PNG cannot be unblurred), round-masks to the glass, and writes the file.
 *
 * Stale keys are fail-safe: an unmounted composable's last bounds linger until overwritten, which
 * only ever blurs *more*, never leaks.
 */
object ShotBlur {
  val regions = ConcurrentHashMap<String, Rect>()

  @Volatile
  var window: Window? = null
    private set

  @Volatile
  var root: View? = null
    private set

  fun attach(win: Window) {
    window = win
    root = win.decorView
  }

  fun report(id: String, rect: Rect) {
    if (rect.width() <= 0 || rect.height() <= 0) {
      regions.remove(id)
      return
    }
    // A region scrolled fully out of the window un-registers: recycled composables stop sending
    // layout events, and their LAST on-screen bounds would otherwise linger as a stale (too
    // generous) blur rect over whatever scrolled into its place.
    val h = root?.height ?: Int.MAX_VALUE
    val w = root?.width ?: Int.MAX_VALUE
    if (rect.bottom <= 0 || rect.top >= h || rect.right <= 0 || rect.left >= w) regions.remove(id)
    else regions[id] = rect
  }

  /** Id classes blurred by the shot receiver, by mode. 'all' additionally masks the owner's own text. */
  val DEFAULT_PREFIXES = listOf("name:", "prev:", "body:", "av:", "attach:", "phone:")
  val ALL_PREFIXES = DEFAULT_PREFIXES + listOf("own:", "ownname:", "ownprev:")

  /**
   * Blur targets for a capture. The demo/fake-account walkthrough is SHARP by design (that's
   * what the fake data is for): blurring is opt-in per shot — 'p2' mosaics everything except
   * the owner's own bubbles/rows, 'all' also mosaics own text. Any other value (absent =
   * default) mosaics nothing.
   */
  fun rectsFor(mode: String?): List<Rect> {
    val prefixes = when (mode) {
      "all" -> ALL_PREFIXES
      "p2" -> DEFAULT_PREFIXES
      else -> return emptyList()
    }
    return regions.filterKeys { k -> prefixes.any { k.startsWith(it) } }.values.toList()
  }
}

/**
 * Register this composable's window bounds with [ShotBlur] under [id]. [active] = false un-registers
 * (used when the row is already known-insensitive, e.g. no PII at all).
 */
@Composable
fun Modifier.shotBlur(id: String, active: Boolean = true): Modifier = then(
  if (!active) Modifier
  else Modifier.onGloballyPositioned { coords ->
    val b: GRect = coords.boundsInWindow()
    ShotBlur.report(
      id,
      Rect(
        b.left.roundToInt(), b.top.roundToInt(),
        b.right.roundToInt(), b.bottom.roundToInt()
      )
    )
  }
)
