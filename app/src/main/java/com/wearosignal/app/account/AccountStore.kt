package com.wearosignal.app.account

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.wearosignal.app.crypto.KeystoreSecretBox
import org.signal.core.util.Base64
import org.signal.libsignal.protocol.IdentityKeyPair
import org.signal.libsignal.zkgroup.profiles.ProfileKey
import org.signal.core.models.ServiceId.ACI
import org.signal.core.models.ServiceId.PNI

/**
 * Persistent storage for the linked account: identity, credentials, and app settings.
 * Sensitive credentials and identity keys are encrypted at rest with Android Keystore AES-GCM.
 */
class AccountStore(context: Context) {

  private val prefs: SharedPreferences = context.getSharedPreferences("account", Context.MODE_PRIVATE)

  init {
    // swo.12 one-time default migration: background polling and read receipts now default ON
    // (owner expectation, first real-hardware sync). A persisted false predates the flip —
    // demo seeding wrote it, and the pre-swo.12 default was false — so upgrade it exactly
    // once; after this marker a deliberate off-switch sticks like any other preference.
    if (!prefs.contains("swo12_defaults_applied")) {
      val wasPollOff = prefs.getBoolean("background_polling_enabled", true) == false
      val wasReceiptsOff = prefs.getBoolean("send_read_receipts", true) == false
      prefs.edit {
        if (wasPollOff) putBoolean("background_polling_enabled", true)
        if (wasReceiptsOff) putBoolean("send_read_receipts", true)
        putBoolean("swo12_defaults_applied", true)
      }
    }
  }

  private fun getSecret(key: String): String? =
    prefs.getString(key, null)?.let { KeystoreSecretBox.decrypt(it) }

  private fun putSecret(key: String, value: String?) = prefs.edit {
    if (value == null) remove(key) else putString(key, KeystoreSecretBox.encrypt(value))
  }

  val isLinked: Boolean
    get() = prefs.getString("aci", null) != null && deviceId > 0

  var aci: ACI?
    get() = prefs.getString("aci", null)?.let { ACI.parseOrNull(it) }
    set(value) = prefs.edit { putString("aci", value?.toString()) }

  var pni: PNI?
    get() = prefs.getString("pni", null)?.let { PNI.parseOrNull(it) }
    set(value) = prefs.edit { putString("pni", value?.toString()) }

  var e164: String?
    get() = prefs.getString("e164", null)
    set(value) = prefs.edit { putString("e164", value) }

  var deviceId: Int
    get() = prefs.getInt("device_id", -1)
    set(value) = prefs.edit { putInt("device_id", value) }

  var password: String?
    get() = getSecret("password")
    set(value) = putSecret("password", value)

  var aciIdentityKeyPair: IdentityKeyPair?
    get() = getSecret("aci_identity")?.let { IdentityKeyPair(Base64.decode(it)) }
    set(value) = putSecret("aci_identity", value?.let { Base64.encodeWithPadding(it.serialize()) })

  var pniIdentityKeyPair: IdentityKeyPair?
    get() = getSecret("pni_identity")?.let { IdentityKeyPair(Base64.decode(it)) }
    set(value) = putSecret("pni_identity", value?.let { Base64.encodeWithPadding(it.serialize()) })

  var profileKey: ProfileKey?
    get() = getSecret("profile_key")?.let { ProfileKey(Base64.decode(it)) }
    set(value) = putSecret("profile_key", value?.let { Base64.encodeWithPadding(it.serialize()) })

  var aciRegistrationId: Int
    get() = prefs.getInt("aci_registration_id", 0)
    set(value) = prefs.edit { putInt("aci_registration_id", value) }

  var pniRegistrationId: Int
    get() = prefs.getInt("pni_registration_id", 0)
    set(value) = prefs.edit { putInt("pni_registration_id", value) }

  var lastPollAt: Long
    get() = prefs.getLong("last_poll_at", 0L)
    set(value) = prefs.edit { putLong("last_poll_at", value) }

  var lastSilentDrainAt: Long
    get() = prefs.getLong("last_silent_drain_at", 0L)
    set(value) = prefs.edit { putLong("last_silent_drain_at", value) }

  var lastPreKeyCheckAt: Long
    get() = prefs.getLong("last_prekey_check_at", 0L)
    set(value) = prefs.edit { putLong("last_prekey_check_at", value) }

  var pollIntervalMinutes: Int
    get() = prefs.getInt("poll_interval_minutes", 5)
    set(value) = prefs.edit { putInt("poll_interval_minutes", value) }

  /**
   * Whether to keep polling in the background on a recurring alarm. ON by default since
   * swo.12: the phone's notification bridge tells the owner a message exists but the watch
   * app still shows nothing, and the owner's expectation (ruling 2026-11-30, first real-hardware
   * sync) is that replies simply arrive. Flip off to trade arrival latency for battery.
   */
  var backgroundPollingEnabled: Boolean
    get() = prefs.getBoolean("background_polling_enabled", true)
    set(value) = prefs.edit { putBoolean("background_polling_enabled", value) }

  /** swo.33: theme id — midnight (default) | daylight | amoled | auto. */
  var themeMode: String
    get() = prefs.getString("theme_mode", "midnight") ?: "midnight"
    set(value) = prefs.edit { putString("theme_mode", value) }

  /** swo.35: accent override id — 'cyan' (default) = no change. */
  var themeAccent: String
    get() = prefs.getString("theme_accent", "cyan") ?: "cyan"
    set(value) = prefs.edit { putString("theme_accent", value) }

  /** swo.28: opt-in instant push receive (persistent websocket). Off = poll only. */
  var receivePushEnabled: Boolean
    get() = prefs.getBoolean("receive_push_enabled", false)
    set(value) = prefs.edit { putBoolean("receive_push_enabled", value) }

  /**
   * Whether reading a thread on the watch sends READ receipts to the senders. ON by default
   * since swo.12 (owner report: sender saw no read receipt): Signal accounts default to
   * read receipts ON, so matching that is the honest mirror. Off-switch stays on the
   * Privacy card. Read syncs to our own devices are always sent regardless.
   */
  var sendReadReceipts: Boolean
    get() = prefs.getBoolean("send_read_receipts", true)
    set(value) = prefs.edit { putBoolean("send_read_receipts", value) }

  /** Debug override: pretend the phone is connected/disconnected. null = use real NodeClient state. */
  var phoneConnectedOverride: Boolean?
    get() = if (prefs.contains("phone_connected_override")) prefs.getBoolean("phone_connected_override", false) else null
    set(value) = prefs.edit { if (value == null) remove("phone_connected_override") else putBoolean("phone_connected_override", value) }

  /** Whether to redact sender name and message content on the lock screen / off-wrist. */
  var lockscreenPrivacyEnabled: Boolean
    get() = prefs.getBoolean("lockscreen_privacy_enabled", true)
    set(value) = prefs.edit { putBoolean("lockscreen_privacy_enabled", value) }

  /**
   * How much an incoming-message notification reveals:
   * 'full' = sender + preview; 'sender' = sender name, generic body; 'body' = generic title,
   * preview; 'none' = generic both (the system timestamp always shows). The per-chat sender /
   * preview switches can only REDUCE this further.
   */
  var notificationPreview: String
    get() = prefs.getString("notif_preview", "full")?.takeIf { it in NOTIF_LEVELS } ?: "full"
    set(value) = prefs.edit { putString("notif_preview", value) }

  /** True while the app runs on seeded demo data instead of a linked account (see DemoData). */
  var demoModeEnabled: Boolean
    get() = prefs.getBoolean("demo_mode", false)
    set(value) = prefs.edit { putBoolean("demo_mode", value) }

  // Media-cache budgets (MB). See AttachmentStore: images keep a newest full-res window,
  // the rest downscales to 2x screen; over-cap media evicts oldest-first and re-downloads
  // on demand (the CDN pointer always stays in the DB until it's 30 days old).
  private fun mbPref(key: String, def: Int, max: Int = 400): Int = prefs.getInt(key, def).coerceIn(10, max)
  var cacheImageMb: Int
    get() = mbPref("cache_image_mb", 100)
    set(value) = prefs.edit { putInt("cache_image_mb", value.coerceIn(10, 400)) }
  var cacheFullResMb: Int
    get() = mbPref("cache_fullres_mb", 50)
    set(value) = prefs.edit { putInt("cache_fullres_mb", value.coerceIn(10, 400)) }
  var cacheVideoMb: Int
    get() = mbPref("cache_video_mb", 150)
    set(value) = prefs.edit { putInt("cache_video_mb", value.coerceIn(10, 400)) }
  var cacheAudioMb: Int
    get() = mbPref("cache_audio_mb", 200)
    set(value) = prefs.edit { putInt("cache_audio_mb", value.coerceIn(10, 400)) }
  var cacheFileMb: Int
    get() = mbPref("cache_file_mb", 50)
    set(value) = prefs.edit { putInt("cache_file_mb", value.coerceIn(10, 400)) }
  /** Total on-watch media budget. When smaller than the sum of the per-type caps it scales
   * those caps down proportionally (AttachmentStore.effectiveCaps) — the per-type numbers are
   * ceilings, the global one is the promise. */
  var cacheGlobalMb: Int
    get() = mbPref("cache_global_mb", 250, max = 2000)
    set(value) = prefs.edit { putInt("cache_global_mb", value.coerceIn(50, 2000)) }

  // ── Optional app-lock PIN (Signal-style) ────────────────────────────────────────
  /** PBKDF2-SHA256(120k, random salt) — the PIN is never stored, only its verifier. */
  private fun pinHash6(pin: String, saltB64: String): String {
    val salt = android.util.Base64.decode(saltB64, android.util.Base64.NO_WRAP)
    val spec = javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)
    val out = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
      .generateSecret(spec).encoded
    return android.util.Base64.encodeToString(out, android.util.Base64.NO_WRAP)
  }
  val hasPin: Boolean
    get() = prefs.getString("pin_hash", null) != null
  fun setPin(pin: String) {
    require(pin.length in 4..8)
    val saltB64 = android.util.Base64.encodeToString(
      ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }, android.util.Base64.NO_WRAP
    )
    prefs.edit {
      putString("pin_salt", saltB64)
      putString("pin_hash", pinHash6(pin, saltB64))
      putLong("pin_lock_until", 0L)
      putInt("pin_fails", 0)
    }
  }
  fun checkPin(pin: String): Boolean {
    if (pinLockUntil > System.currentTimeMillis()) return false
    val want = prefs.getString("pin_hash", null) ?: return true
    val salt = prefs.getString("pin_salt", null) ?: return true
    val ok = pin.length in 4..8 && pinHash6(pin, salt) == want
    val fails = if (ok) 0 else prefs.getInt("pin_fails", 0) + 1
    val lockUntil = if (fails >= 5) {
      System.currentTimeMillis() + 30_000L * (1L shl (fails - 5).coerceAtMost(6))
    } else 0L
    prefs.edit {
      putInt("pin_fails", if (fails >= 5) 0 else fails)
      putLong("pin_lock_until", lockUntil)
    }
    return ok
  }
  fun clearPin() = prefs.edit {
    remove("pin_hash"); remove("pin_salt"); remove("pin_fails"); remove("pin_lock_until")
  }
  val pinLockUntil: Long
    get() = prefs.getLong("pin_lock_until", 0L)

  /** Pinch-to-resize factor for chat and conversation-list text (like Hermes Wear). */
  var uiTextScale: Float
    get() = prefs.getFloat("ui_text_scale", 1f).coerceIn(0.75f, 1.5f)
    set(value) = prefs.edit { putFloat("ui_text_scale", value.coerceIn(0.75f, 1.5f)) }

  /** Message-preview lines on the conversation list, 0-5 (owner 2026-12-02: "I want to
   * choose how many lines of message preview I could have"). Zoom-out buys bonus lines. */
  var previewLines: Int
    get() = prefs.getInt("preview_lines", 1).coerceIn(0, 5)
    set(value) = prefs.edit { putInt("preview_lines", value.coerceIn(0, 5)) }

  /** User-customizable 9 favorite emojis for the quick emoji bar. */
  var favoriteEmojis: List<String>
    get() {
      val saved = prefs.getString("favorite_emojis", null)
        ?.split("\n")
        ?.filter { it.isNotBlank() }
        ?.take(9)
      return if (saved != null && saved.size == 9) saved else DEFAULT_FAVORITE_EMOJIS
    }
    set(value) = prefs.edit {
      putString("favorite_emojis", value.take(9).joinToString("\n"))
    }

  /** User-customizable 5 quick replies shown below the composer bar in every chat. */
  var quickReplies: List<String>
    get() {
      val saved = prefs.getString("quick_replies", null)
        ?.split("\n")
        ?.filter { it.isNotBlank() }
        ?.take(5)
      return if (saved != null && saved.size == 5) saved else DEFAULT_QUICK_REPLIES
    }
    set(value) = prefs.edit {
      putString("quick_replies", value.take(5).joinToString("\n"))
    }

  /** Up to 3 pinned conversation peer IDs kept at the top of the home chat list. */
  var pinnedPeers: List<String>
    get() = prefs.getString("pinned_peers", null)
      ?.split("\n")
      ?.filter { it.isNotBlank() }
      ?.distinct()
      ?.take(MAX_PINNED_CHATS)
      ?: emptyList()
    set(value) = prefs.edit {
      putString("pinned_peers", value.distinct().take(MAX_PINNED_CHATS).joinToString("\n"))
    }

  /** Toggles pin state for [peer]. Returns false only if trying to pin when 3 chats are already pinned. */
  fun togglePin(peer: String): Boolean {
    val current = pinnedPeers.toMutableList()
    if (peer in current) {
      current.remove(peer)
      pinnedPeers = current
      return true
    }
    if (current.size >= MAX_PINNED_CHATS) return false
    current.add(0, peer)
    pinnedPeers = current
    return true
  }

  fun unpin(peer: String) {
    val current = pinnedPeers
    if (peer in current) {
      pinnedPeers = current.filterNot { it == peer }
    }
  }

  /**
   * The floating main button at the bottom of the home screen (fork addition, orb-redesign):
   * "orb" renders the Hermes-style dark disc (this fork's default), "glass" keeps upstream's
   * glowing blue Liquid Glass circle. Unknown values fall back to the fork default.
   */
  var mainButtonStyle: String
    get() = prefs.getString("main_button_style", "orb")?.takeIf { it in MAIN_BUTTON_STYLES } ?: "orb"
    set(value) = prefs.edit { putString("main_button_style", value) }

  /** What the orb's tap does: "talk" (default — hold to record a voice note in the
   *  most recent chat), "settings", "keyboard", or "poll". Planets fan out on hold,
   *  so every lane stays one gesture away whatever this default is.
   *  Legacy value "compose" (pre-orb home) migrates to "keyboard" — same device-default-IME lane. */
  var mainButtonAction: String
    get() {
      val raw = prefs.getString("main_button_action", "talk")
      if (raw == "compose") return "keyboard"
      return raw?.takeIf { it in MAIN_BUTTON_ACTIONS } ?: "talk"
    }
    set(value) = prefs.edit { putString("main_button_action", value) }

  /** Where the orb floats on the home pair: "bottom-left", "bottom-center" (default), "bottom-right". */
  var orbPosition: String
    get() = prefs.getString("orb_position", "bottom-center")?.takeIf { it in ORB_POSITIONS } ?: "bottom-center"
    set(value) = prefs.edit { putString("orb_position", value) }

  /**
   * Screenshot protection (mirrors Signal Android's Screen Security): on by default, sets
   * FLAG_SECURE so screen captures, recents thumbnails, and non-secure displays never see chat
   * content. Toggle OFF for adb screencap proof and agent-driven UI automation.
   */
  var screenshotProtectionEnabled: Boolean
    get() = prefs.getBoolean("screenshot_protection", true)
    set(value) = prefs.edit { putBoolean("screenshot_protection", value) }

  /**
   * The reaction dial's orbiting emoji, in ring order (owner 2026-12-02: customisable — the
   * dial always leads with ＋ then ❌-cancel, then exactly these, then 💥 on own messages).
   * Settings ▸ Reaction dial edits slots in place; corrupt/blank entries fall back to defaults.
   */
  var dialEmojis: List<String>
    get() = prefs.getString("dial_emojis", null)
      ?.split(',')?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }
      ?: DEFAULT_DIAL_EMOJIS
    set(value) = prefs.edit { putString("dial_emojis", value.take(6).joinToString(",")) }

  /**
   * swo.34 (upstream W1): the dial learns. Every reaction the wearer sends bumps a
   * usage count; an emoji used 3+ times that is NOT on the dial silently takes the
   * last slot (slot 6, the far one). No dialogs, no settings needed — the watch just
   * gets friendlier, exactly like Signal's own keyboard learning.
   */
  fun learnEmoji(emoji: String) {
    val trimmed = emoji.trim()
    if (trimmed.isEmpty()) return
    val counts = mutableMapOf<String, Int>()
    prefs.getString("emoji_usage_counts", null)?.split("\n")?.forEach { line ->
      val parts = line.split("\t")
      if (parts.size == 2) {
        val c = parts[1].toIntOrNull()
        if (parts[0].isNotBlank() && c != null && c > 0) counts[parts[0]] = c
      }
    }
    val n = (counts[trimmed] ?: 0) + 1
    counts[trimmed] = n
    prefs.edit {
      putString(
        "emoji_usage_counts",
        counts.entries.sortedByDescending { it.value }.take(32)
          .joinToString("\n") { "${it.key}\t${it.value}" }
      )
    }
    val dial = dialEmojis.toMutableList()
    if (n >= 3 && trimmed !in dial) {
      val top = counts.entries.sortedByDescending { it.value }.map { it.key }
      val least = dial.filterNot { it in top }.lastOrNull()
        ?: dial.filter { it in top }.minByOrNull { counts[it] ?: 0 }
      if (dial.size >= 6 && least != null && least != trimmed) {
        dial[dial.indexOf(least)] = trimmed
        dialEmojis = dial
      }
    }
  }

  /** Upstream-parity helper: usage-ranked emojis padded with defaults. */
  fun topUsedEmojis(limit: Int = 6): List<String> {
    val used = prefs.getString("emoji_usage_counts", null)?.split("\n")?.mapNotNull { line ->
      val parts = line.split("\t")
      if (parts.size == 2 && parts[1].toIntOrNull() != null) parts[0] else null
    } ?: emptyList()
    val out = LinkedHashSet<String>()
    used.forEach { if (out.size < limit) out.add(it) }
    DEFAULT_FAVORITE_EMOJIS.forEach { if (out.size < limit) out.add(it) }
    return out.toList().take(limit)
  }

  /** Per-chat notification mute (overrides global notifications for this chat). */
  fun isChatMuted(peer: String): Boolean = prefs.getBoolean("chat_muted_$peer", false)
  fun setChatMuted(peer: String, muted: Boolean) = prefs.edit { putBoolean("chat_muted_$peer", muted) }

  /** Per-chat notification privacy: whether to show sender name in notifications. */
  fun showSenderForChat(peer: String): Boolean = prefs.getBoolean("chat_show_sender_$peer", true)
  fun setShowSenderForChat(peer: String, show: Boolean) = prefs.edit { putBoolean("chat_show_sender_$peer", show) }

  /** Per-chat notification privacy: whether to show message preview in notifications. */
  fun showMessageForChat(peer: String): Boolean = prefs.getBoolean("chat_show_msg_$peer", true)
  fun setShowMessageForChat(peer: String, show: Boolean) = prefs.edit { putBoolean("chat_show_msg_$peer", show) }

  fun clear() {
    prefs.edit { clear() }
  }

  companion object {
    const val MAX_PINNED_CHATS = 3
    val MAIN_BUTTON_STYLES = setOf("orb", "glass")
    val MAIN_BUTTON_ACTIONS = setOf("settings", "talk", "keyboard", "poll")
    val ORB_POSITIONS = setOf("bottom-left", "bottom-center", "bottom-right")
    val NOTIF_LEVELS = setOf("full", "sender", "body", "none")
    val DEFAULT_FAVORITE_EMOJIS = listOf("👍", "❤️", "😂", "😊", "🙏", "👌", "🔥", "😢", "🎉")
    // Reaction-dial orbit planets (owner picks them in Settings ▸ Reaction dial). SEATS:
    // slot 1 sits straight BELOW the center thumb (default 👎 — "go down is thumbs-down"),
    // slots 2-5 ride the east arc, slot 6 takes the old 🔑 seat at the west (default 💯 —
    // "replace the key with the 100", owner 2026-12-02).
    val DEFAULT_DIAL_EMOJIS = listOf("👎", "❤️", "😂", "😮", "😢", "💯")
    val DEFAULT_QUICK_REPLIES = listOf("Ok 👍", "Ya voy", "En un momento", "Gracias", "Te llamo luego")
  }
}
