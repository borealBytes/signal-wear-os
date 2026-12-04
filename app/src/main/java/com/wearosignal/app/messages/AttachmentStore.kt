package com.wearosignal.app.messages

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.wearosignal.app.AppDeps
import org.signal.core.util.logging.Log
import org.whispersystems.signalservice.api.crypto.AttachmentCipherInputStream
import org.whispersystems.signalservice.api.util.AttachmentPointerUtil
import java.io.File

/**
 * The message-media cache. Budgeted, self-healing, re-downloadable:
 *
 * - Three buckets, each with a user-settable cap (Settings → Storage): IMAGES (default
 *   100 MB), VIDEO (default 150 MB), FILES (default 50 MB — documents, voice notes and
 *   animated GIF/WebP stickers, which are never re-encoded).
 * - Images are kept at FULL RESOLUTION while they fit inside the newest slice of the
 *   bucket ([fullResBytes], default 50 MB); once the full-res window overflows, the
 *   OLDEST images are automatically downscaled to 2x the watch screen (still crisp on
 *   the glass, ~10x smaller). The CDN pointer is never dropped after a successful
 *   download, so eviction or downscaling always leaves re-download possible.
 * - Over any bucket's cap the oldest files are deleted outright (the pointer remains
 *   and the media streams back on next view/poll — re-downloading is the cheap escape
 *   valve for a full watch).
 *
 * On-disk naming: `att_<messageId>.<ext>` originals; downscaled images become
 * `att_<messageId>.ds.jpg`. The DB always tracks the live path + keeps the pointer.
 */
class AttachmentStore(context: Context) {

  companion object {
    private val TAG = Log.tag(AttachmentStore::class)
    private const val MAX_DOWNLOAD_BYTES = 50L * 1024 * 1024
    private const val MAX_DOWNLOADS_PER_RUN = 6
    private const val POINTER_TTL_MS = 30L * 24 * 60 * 60 * 1000
    private const val FULLRES_JPEG_QUALITY = 82
  }

  enum class Bucket { IMAGES, VIDEO, AUDIO, FILES }

  data class CacheUsage(
    val imagesBytes: Long, val videosBytes: Long, val audioBytes: Long, val filesBytes: Long,
    val fullResImagesBytes: Long, val fileCount: Int, val globalCapBytes: Long
  ) {
    val totalBytes: Long get() = imagesBytes + videosBytes + audioBytes + filesBytes
  }

  /** Effective MB budgets after the global cap scales the per-type ceilings down. */
  data class BucketCaps(
    val imagesMb: Int, val fullResMb: Int, val videoMb: Int, val audioMb: Int,
    val filesMb: Int, val globalMb: Int, val scale: Float
  )

  private val dir = File(context.filesDir, "attachments").apply { mkdirs() }

  /** Downscale target: 2x the larger screen dimension, in px (Wear Ultra: 454 → 908). */
  private val targetPx = 2 * maxOf(
    context.resources.displayMetrics.widthPixels,
    context.resources.displayMetrics.heightPixels
  ).coerceAtLeast(360)

  private fun MB(mb: Int) = mb.toLong() * 1024 * 1024

  private fun bucketOf(name: String): Bucket? = when {
    !name.startsWith("att_") || name.contains(".tmp") -> null
    name.endsWith(".mp4") -> Bucket.VIDEO
    name.endsWith(".jpg") || name.endsWith(".png") || name.endsWith(".ds.jpg") ->
      if (name.contains(".gif") || name.contains(".webp")) Bucket.FILES else Bucket.IMAGES
    name.endsWith(".m4a") || name.endsWith(".ogg") || name.endsWith(".mp3") -> Bucket.AUDIO
    name.endsWith(".gif") || name.endsWith(".webp") -> Bucket.FILES
    else -> Bucket.FILES // documents
  }

  /**
   * Downloads pending (or evicted) attachments within the per-run budget, then applies
   * the size policy. Call after a drain while the network is usable. Never throws.
   */
  fun downloadPending(onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }) {
    val db = AppDeps.database.writableDatabase
    val cutoff = System.currentTimeMillis() - POINTER_TTL_MS
    db.execSQL(
      "UPDATE messages SET attachment_pointer = NULL WHERE attachment_pointer IS NOT NULL AND sent_at < ?",
      arrayOf(cutoff)
    )

    val pending = mutableListOf<Triple<Long, String, ByteArray>>()
    db.rawQuery(
      "SELECT _id, attachment_type, attachment_pointer FROM messages WHERE attachment_pointer IS NOT NULL AND attachment_path IS NULL ORDER BY sent_at DESC LIMIT $MAX_DOWNLOADS_PER_RUN",
      emptyArray()
    ).use { cursor ->
      while (cursor.moveToNext()) pending += Triple(cursor.getLong(0), cursor.getString(1) ?: "", cursor.getBlob(2))
    }
    pending.forEachIndexed { index, (messageId, mimeType, pointerBytes) ->
      onProgress(index + 1, pending.size)
      try {
        download(messageId, mimeType, pointerBytes)
      } catch (t: Throwable) {
        Log.w(TAG, "Attachment download for message $messageId failed; will retry", t)
      }
    }
    maintenance()
  }

  fun saveLocalAudio(source: File, timestamp: Long): File {
    val target = File(dir, "att_sent_$timestamp.m4a")
    source.copyTo(target, overwrite = true)
    return target
  }

  private fun download(messageId: Long, mimeType: String, pointerBytes: ByteArray) {
    val pointer = AttachmentPointerUtil.createSignalAttachmentPointer(pointerBytes)
    val digest = pointer.digest.orElse(null)
    if (digest == null) {
      Log.w(TAG, "Attachment for message $messageId has no digest; dropping")
      clearPointer(messageId)
      return
    }
    val encrypted = File.createTempFile("attachment", ".tmp", dir)
    val decrypted = File.createTempFile("attachment", ".tmp", dir)
    try {
      val stream = AppDeps.net.messageReceiver.retrieveAttachment(
        pointer, encrypted, MAX_DOWNLOAD_BYTES,
        AttachmentCipherInputStream.IntegrityCheck.forEncryptedDigest(digest)
      )
      stream.use { input -> decrypted.outputStream().use { input.copyTo(it) } }

      val file = when {
        mimeType.startsWith("audio/") -> {
          val ext = when {
            mimeType.contains("ogg") -> "ogg"
            mimeType.contains("mpeg") || mimeType.contains("mp3") -> "mp3"
            else -> "m4a"
          }
          File(dir, "att_$messageId.$ext").also { decrypted.copyTo(it, overwrite = true) }
        }
        mimeType.startsWith("video/") ->
          File(dir, "att_$messageId.mp4").also { decrypted.copyTo(it, overwrite = true) }
        mimeType == "image/gif" || mimeType == "image/webp" -> {
          // Animated formats keep their original bytes (no re-encode possible anyway).
          val ext = if (mimeType == "image/gif") "gif" else "webp"
          File(dir, "att_$messageId.$ext").also { decrypted.copyTo(it, overwrite = true) }
        }
        mimeType.startsWith("image/") -> {
          // Keep the FULL-RES original; the maintenance pass decides what gets downscaled.
          val ext = if (mimeType == "image/png") "png" else "jpg"
          File(dir, "att_$messageId.$ext").also { decrypted.copyTo(it, overwrite = true) }
        }
        else -> {
          // Documents land verbatim into the FILES bucket.
          val raw = pointer.fileName.orElse(null)
          val dot = raw?.lastIndexOf('.') ?: -1
          val ext = if (raw != null && dot in 0..(raw.length - 2) && raw.length - dot <= 6)
              raw.substring(dot + 1).lowercase()
            else when {
              mimeType.contains("pdf") -> "pdf"
              mimeType.contains("zip") -> "zip"
              else -> "bin"
            }
          val out = File(dir, "att_$messageId.$ext")
          out.outputStream().use { decrypted.inputStream().copyTo(it) }
          out
        }
      }

      AppDeps.database.writableDatabase.execSQL(
        "UPDATE messages SET attachment_path = ? WHERE _id = ?",
        arrayOf(file.path, messageId)
      )
      Log.i(TAG, "Cached attachment ($mimeType) for message $messageId (${file.length() / 1024} KB)")
    } finally {
      encrypted.delete()
      decrypted.delete()
    }
  }

  private fun clearPointer(messageId: Long) {
    AppDeps.database.writableDatabase.execSQL(
      "UPDATE messages SET attachment_pointer = NULL WHERE _id = ?",
      arrayOf(messageId)
    )
  }

  /** Current cache footprint per bucket (for the Storage settings page). */
  fun usage(): CacheUsage {
    var images = 0L; var videos = 0L; var audio = 0L; var files = 0L; var fullres = 0L; var count = 0
    for (f in dir.listFiles() ?: emptyArray()) {
      val b = bucketOf(f.name) ?: continue
      count++
      when (b) {
        Bucket.IMAGES -> { images += f.length(); if (!f.name.contains(".ds.")) fullres += f.length() }
        Bucket.VIDEO -> videos += f.length()
        Bucket.AUDIO -> audio += f.length()
        Bucket.FILES -> files += f.length()
      }
    }
    return CacheUsage(images, videos, audio, files, fullres, count,
      MB(AppDeps.account.cacheGlobalMb).coerceAtLeast(1L))
  }

  /**
   * Enforces the budget: orphan purge → full-res window → per-bucket caps.
   * Images outside the newest [fullRes] slice get downscaled (oldest first) before any
   * image is deleted; video and files are simply evicted oldest-first. Pointers stay in
   * the DB on eviction so the media re-downloads when it's viewed again.
   */
  /** Per-type caps are ceilings; the global budget is the promise. When the configured
   * ceilings overflow it, every cap is scaled down by the same factor so the mix keeps
   * its shape and the sum can never exceed the global number. */
  fun effectiveCaps(acct: com.wearosignal.app.account.AccountStore): BucketCaps {
    val g = acct.cacheGlobalMb
    val sum = acct.cacheImageMb + acct.cacheVideoMb + acct.cacheAudioMb + acct.cacheFileMb
    val scale = if (sum > g) g.toFloat() / sum else 1f
    fun sc(v: Int) = maxOf(10, (v * scale).toInt())
    return BucketCaps(
      imagesMb = sc(acct.cacheImageMb),
      fullResMb = minOf(sc(acct.cacheFullResMb), sc(acct.cacheImageMb)),
      videoMb = sc(acct.cacheVideoMb),
      audioMb = sc(acct.cacheAudioMb),
      filesMb = sc(acct.cacheFileMb),
      globalMb = g, scale = scale
    )
  }

  fun maintenance() {
    val db = AppDeps.database.writableDatabase
    val referenced = mutableSetOf<String>()
    db.rawQuery("SELECT attachment_path FROM messages WHERE attachment_path IS NOT NULL", emptyArray())
      .use { c -> while (c.moveToNext()) referenced += c.getString(0) }

    val all = (dir.listFiles() ?: return).toMutableList()
    for (f in all) {
      val b = bucketOf(f.name)
      if (b == null || f.path !in referenced) {
        f.delete()
        db.execSQL("UPDATE messages SET attachment_path = NULL WHERE attachment_path = ?", arrayOf(f.path))
      }
    }
    val live = (dir.listFiles() ?: return).filter { bucketOf(it.name) != null }.sortedBy { it.lastModified() }

    val acct = AppDeps.account
    val caps = effectiveCaps(acct)
    val videoCap = MB(caps.videoMb)
    val audioCap = MB(caps.audioMb)
    val filesCap = MB(caps.filesMb)
    val imagesCap = MB(caps.imagesMb)
    val fullResCap = MB(caps.fullResMb)

    // Video + files: evict oldest until under cap.
    for ((cap, bucket) in listOf(
      videoCap to Bucket.VIDEO, audioCap to Bucket.AUDIO, filesCap to Bucket.FILES
    )) {
      var total = live.filter { bucketOf(it.name) == bucket }.sumOf { it.length() }
      for (f in live.filter { bucketOf(it.name) == bucket }) {
        if (total <= cap) break
        total -= f.length()
        f.delete()
        db.execSQL("UPDATE messages SET attachment_path = NULL WHERE attachment_path = ?", arrayOf(f.path))
      }
    }

    // Images, two phases:
    //  A. Full-res window overflow → downscale OLDEST originals first (keeps newest crisp).
    //  B. Bucket still over cap → evict: downscaled copies first (worst quality), then
    //     downscale whatever full-res remains, and only as a last resort delete originals.
    val originals = live.filter { bucketOf(it.name) == Bucket.IMAGES && !it.name.contains(".ds.") }
      .sortedBy { it.lastModified() }.toMutableList()
    val downscaled = live.filter { bucketOf(it.name) == Bucket.IMAGES && it.name.contains(".ds.") }
      .sortedBy { it.lastModified() }.toMutableList()
    var fullres = originals.sumOf { it.length() }
    var total = fullres + downscaled.sumOf { it.length() }
    fun evict(f: File) {
      total -= f.length()
      f.delete()
      db.execSQL("UPDATE messages SET attachment_path = NULL WHERE attachment_path = ?", arrayOf(f.path))
    }
    while (fullres > fullResCap) {
      val victim = originals.firstOrNull() ?: break
      originals.removeAt(0)
      val small = downscale(victim) ?: run { evict(victim); fullres -= victim.length(); continue }
      fullres = fullres - victim.length() + small.length() - small.length() // small counts as DOWNSCALED, not full-res
      total = total - victim.length() + small.length()
      downscaled += small
    }
    while (total > imagesCap) {
      if (downscaled.isNotEmpty() && downscaled.count { it.exists() } > 0) {
        val f = downscaled.first { it.exists() }.let { it }
        downscaled.remove(f); evict(f); continue
      }
      val orig = originals.firstOrNull { it.exists() } ?: break
      originals.remove(orig)
      val small = downscale(orig)
      if (small == null) { evict(orig) } else { downscaled += small; total = total - orig.length() + small.length() }
    }

    // C. Global budget: beats every per-type ceiling. Oldest file across all buckets goes
    // first; original images get one downscale chance before deletion.
    val globalCap = MB(caps.globalMb)
    val remain = (dir.listFiles() ?: return)
      .filter { bucketOf(it.name) != null }.sortedBy { it.lastModified() }.toMutableList()
    var sum = remain.sumOf { it.length() }
    while (sum > globalCap) {
      val v = remain.firstOrNull() ?: break
      remain.removeAt(0)
      if (bucketOf(v.name) == Bucket.IMAGES && !v.name.contains(".ds.")) {
        val small = downscale(v)
        if (small != null) {
          sum = sum - v.length() + small.length()
          remain += small
          remain.sortBy { it.lastModified() }
          continue
        }
      }
      sum -= v.length()
      v.delete()
      db.execSQL("UPDATE messages SET attachment_path = NULL WHERE attachment_path = ?", arrayOf(v.path))
    }
  }

  private fun downscale(source: File): File? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(source.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    if (maxOf(bounds.outWidth, bounds.outHeight) <= targetPx) return null // already small
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= targetPx) sample *= 2
    val bmp = BitmapFactory.decodeFile(source.path, BitmapFactory.Options().apply { inSampleSize = sample })
      ?: return null
    val out = File(source.parentFile, source.name.substringBeforeLast('.') + ".ds.jpg")
    return try {
      out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, FULLRES_JPEG_QUALITY, it) }
      source.delete()
      AppDeps.database.writableDatabase.execSQL(
        "UPDATE messages SET attachment_path = ? WHERE attachment_path = ?",
        arrayOf(out.path, source.path)
      )
      out
    } catch (t: Throwable) {
      out.delete(); null
    } finally {
      bmp.recycle()
    }
  }

  /** Viewer-scale decode (zoom/pan): long edge capped at 1400 px, not the bubble target. */
  fun decodeForViewer(path: String): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1400) sample *= 2
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
  }

  /** Memory-safe decode for rendering: never exceeds [targetPx] on the long edge. */
  fun decodeForDisplay(path: String): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= targetPx) sample *= 2
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
  }
}
