package com.wearosignal.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import com.wearosignal.app.ui.ShotBlur
import org.signal.core.util.logging.Log
import java.io.File
import kotlin.math.roundToInt
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * DEV-ONLY on-device screenshot tool (the wearosignal twin of hermes-wearos' circle-shot.sh +
 * privacy-mosaic pipeline — but the blur happens BEFORE any pixel leaves the watch):
 *
 *   adb -s $SERIAL shell am broadcast -n com.wearosignal.app/com.wearosignal.app.debug.DevShotReceiver \
 *       -e shot thread-self              # privacy-class blur (default)
 *   ... -e shot x -e blur p2   # mosaic all P2 (names/avatars/previews/phones/incoming bodies)
 *   ... -e shot x -e blur all  # also mosaic the owner's own message text
 * (no -e blur = SHARP — the fake-account walkthrough has no real P2 to protect)
 *
 * Flow: PixelCopy the app window (full square panel, like adb screencap) → mosaic every
 * [ShotBlur] region whose id class the mode selects (area-downsample + nearest-upsample: the
 * mosaic destroys the pixels, so a shipped PNG cannot be unblurred) → mask to the round glass
 * (corners become transparent, exactly the circle-shot doctrine) → write
 * `<external-files>/shots/<name>_<ts>.png` and log `SwoShot written <path>`.
 *
 * Requires MainActivity in the foreground (PixelCopy needs a live window).
 */
class DevShotReceiver : BroadcastReceiver() {

  companion object {
    private val TAG = Log.tag(DevShotReceiver::class)
  }

  override fun onReceive(context: Context, intent: Intent) {
    // Side-channel dev hooks (no window needed): -e demo seed|wipe, -e sec on|off.
    intent.getStringExtra("demo")?.let { what ->
      if (what == "seed") com.wearosignal.app.messages.DemoData.seed(context)
      else com.wearosignal.app.AppDeps.clearAllLocalData(context)
      Log.i(TAG, "SwoShot demo $what done")
    }
    intent.getStringExtra("sec")?.let { what ->
      com.wearosignal.app.AppDeps.account.screenshotProtectionEnabled = what == "on"
      Log.i(TAG, "SwoShot sec=$what")
    }
    intent.getStringExtra("pin")?.let { v ->
      if (v == "clear") com.wearosignal.app.AppDeps.account.clearPin()
      else com.wearosignal.app.AppDeps.account.setPin(v.filter { it.isDigit() })
      com.wearosignal.app.ui.AppLock.unlocked = true
      Log.i(TAG, "SwoPin ok")
    }
    intent.getStringExtra("maint")?.let {
      android.os.Handler(android.os.Looper.getMainLooper()).post {
        try {
          com.wearosignal.app.AppDeps.attachments.maintenance()
          Log.i(TAG, "SwoMaint done")
        } catch (t: Throwable) {
          Log.w(TAG, "SwoMaint crashed", t)
        }
      }
    }
    val name = (intent.getStringExtra("shot") ?: "shot").replace(Regex("[^A-Za-z0-9_.-]"), "_")
    val mode = intent.getStringExtra("blur")
    if (intent.getStringExtra("shot") == null) {
      // No shot requested: the demo/sec hooks above are the whole job.
      val p = goAsync(); p.finish(); return
    }
    val window: Window? = ShotBlur.window
    val root = ShotBlur.root
    val pending = goAsync()
    if (window == null || root == null || !root.isAttachedToWindow) {
      Log.i(TAG, "SwoShot skipped — no live app window (open the app first)")
      pending.finish()
      return
    }
    Handler(Looper.getMainLooper()).post {
      try {
        capture(context, window, name, mode)
      } catch (t: Throwable) {
        Log.w(TAG, "SwoShot crashed", t)
      } finally {
        pending.finish()
      }
    }
  }

  private fun capture(context: Context, window: Window, name: String, mode: String?) {
    val root = window.decorView
    val w = root.width
    val h = root.height
    if (w <= 0 || h <= 0) {
      Log.i(TAG, "SwoShot skipped — zero-size window")
      return
    }
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val latch = CountDownLatch(1)
    var ok = false
    // The callback MUST run off the main looper: we block the main thread on the latch.
    val copyThread = HandlerThread("DevShotCopy").apply { start() }
    PixelCopy.request(window, bmp, { result ->
      ok = result == PixelCopy.SUCCESS
      latch.countDown()
    }, Handler(copyThread.looper))
    val delivered = latch.await(3, TimeUnit.SECONDS)
    copyThread.quitSafely()
    if (!delivered || !ok) {
      Log.i(TAG, "SwoShot failed — PixelCopy did not deliver (mode=$mode)")
      return
    }

    val rects = ShotBlur.rectsFor(mode)
    rects.forEach { mosaic(bmp, it) }
    val out = circleMask(bmp)

    val dir = File(context.getExternalFilesDir(null), "shots").apply { mkdirs() }
    val file = File(dir, "${name}_${System.currentTimeMillis()}.png")
    file.outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    Log.i(TAG, "SwoShot written ${file.absolutePath} rects=${rects.size}")
  }

  /** Irreversible region mosaic: area-average down, blocky up, draw back over the region. */
  private fun mosaic(bmp: Bitmap, src: Rect) {
    val r = Rect(src)
    if (!r.intersect(0, 0, bmp.width, bmp.height)) return
    if (r.width() < 6 || r.height() < 6) return
    r.inset(-2, -2) // catch glyph ascenders/anti-alias edges: blur more, never less
    r.intersect(0, 0, bmp.width, bmp.height)
    val region = Bitmap.createBitmap(bmp, r.left, r.top, r.width(), r.height())
    val f = (minOf(r.width(), r.height()) / 10f).coerceIn(8f, 16f)
    val small = Bitmap.createScaledBitmap(
      region,
      (r.width() / f).roundToInt().coerceAtLeast(2),
      (r.height() / f).roundToInt().coerceAtLeast(2),
      true // AREA downsample: averages the pixels away
    )
    val big = Bitmap.createScaledBitmap(small, r.width(), r.height(), false) // nearest up = blocks
    Canvas(bmp).drawBitmap(big, r.left.toFloat(), r.top.toFloat(), Paint())
    region.recycle()
  }

  /** Inscribed-circle mask: pixels outside the round glass become fully transparent. */
  private fun circleMask(bmp: Bitmap): Bitmap {
    val out = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val path = Path().apply {
      addCircle(bmp.width / 2f, bmp.height / 2f, minOf(bmp.width, bmp.height) / 2f, Path.Direction.CW)
    }
    canvas.clipPath(path)
    canvas.drawBitmap(bmp, 0f, 0f, null)
    return out
  }
}
