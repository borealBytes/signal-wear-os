package com.wearosignal.app.messages

import android.content.Context
import com.wearosignal.app.AppDeps
import org.signal.core.models.ServiceId.ACI

/**
 * Unpaired-preview data (the fork's 'try before you link'): before a real pairing, the app can
 * be seeded with a fictional account — fake people (hex-only demo ACIs, Signal-doc 555 numbers),
 * one group, a note-to-self thread, a photo bubble, reactions and an unread row — so every screen
 * renders and screenshots need no redaction (no real PII exists to leak).
 *
 * Exit is deliberately blunt: Settings → 'Exit demo preview' runs AppDeps.clearAllLocalData()
 * (the same full wipe as unlinking), landing back on the pairing screen. Real pairing simply
 * re-links over the top; the seed is idempotent.
 */
object DemoData {

  // Demo identities (hex-only UUIDs so ACI.parse accepts them; values deliberately meaningless).
  const val SELF = "6f47ac10-6d4d-4d4d-8d4d-000000000001"
  private const val ADA = "6f47ac10-6d4d-4d4d-8d4d-000000000002"
  private const val GRACE = "6f47ac10-6d4d-4d4d-8d4d-000000000003"
  private const val KAI = "6f47ac10-6d4d-4d4d-8d4d-000000000004"
  private const val MIRA = "6f47ac10-6d4d-4d4d-8d4d-000000000005"
  private const val CREW = "6f47ac10-6d4d-4d4d-8d4d-0000000000c1"

  private const val SELF_E164 = "+155****0550"

  /** (Re)seed the demo rows and pretend account. Safe to call twice. */
  fun seed(context: Context) {
    val db = AppDeps.database.writableDatabase
    val already = db.rawQuery(
      "SELECT 1 FROM contacts WHERE aci = ? LIMIT 1", arrayOf(ADA)
    ).use { it.moveToFirst() }
    if (already) return

    db.execSQL(
      "INSERT INTO contacts(aci, name, fetched_at) VALUES (?,?,?)",
      arrayOf(ADA, "Ada", System.currentTimeMillis())
    )
    db.execSQL("INSERT INTO contacts(aci, name, fetched_at) VALUES (?,?,?)", arrayOf(GRACE, "Grace", System.currentTimeMillis()))
    db.execSQL("INSERT INTO contacts(aci, name, fetched_at) VALUES (?,?,?)", arrayOf(KAI, "Kai", System.currentTimeMillis()))
    db.execSQL("INSERT INTO contacts(aci, name, fetched_at) VALUES (?,?,?)", arrayOf(MIRA, "Mira", System.currentTimeMillis()))
    db.execSQL("INSERT INTO contacts(aci, name, fetched_at) VALUES (?,?,?)", arrayOf(SELF, "Note to self", System.currentTimeMillis()))
    db.execSQL(
      "INSERT INTO groups(group_id, master_key, revision, title, members, fetched_at) VALUES (?,X'00',1,?,NULL,?)",
      arrayOf(CREW, "Launch Crew", System.currentTimeMillis())
    )
    db.execSQL("INSERT INTO directory(e164, aci, name) VALUES (?,?,?)", arrayOf("+155****0101", ADA, "Ada"))
    db.execSQL("INSERT INTO directory(e164, aci, name) VALUES (?,?,?)", arrayOf("+155****0102", GRACE, "Grace"))
    db.execSQL("INSERT INTO directory(e164, aci, name) VALUES (?,?,?)", arrayOf("+155****0103", KAI, "Kai"))
    db.execSQL("INSERT INTO directory(e164, aci, name) VALUES (?,?,?)", arrayOf("+155****0104", MIRA, "Mira"))

    val now = System.currentTimeMillis()
    fun min(ago: Int) = now - ago * 60_000L
    val repo = AppDeps.messages
    fun msg(
      peer: String, sender: String, body: String, at: Long,
      fromSelf: Boolean, group: String? = null, attachmentType: String? = null
    ) {
      repo.insert(peer, sender, group, body, at, at, fromSelf, attachmentType = attachmentType)
    }

    // — Ada: an active 1:1 with a reaction each way —
    val ada1 = min(42); val self1 = min(40); val ada2 = min(38); val self2 = min(2)
    msg(ADA, ADA, "Shipping tonight? 🚀", ada1, false)
    msg(ADA, SELF, "Pushing the last commit now", self1, true)
    msg(ADA, ADA, "Orb looks gorgeous 👌", ada2, false)
    msg(ADA, SELF, "Settings screenshots included too", self2, true)
    markReadDelivered(ADA, SELF, self2)
    markReadDelivered(ADA, SELF, self1)
    repo.applyReaction(ADA, ada2, ADA, SELF, "👍", false)
    repo.applyReaction(ADA, self1, SELF, ADA, "❤️", false)

    // — Grace: a photo bubble —
    msg(GRACE, GRACE, "", min(130), false, attachmentType = "image/png")

    // — Launch Crew: group traffic, one unread from Kai —
    msg(CREW, KAI, "Reviewing the PR", min(95), false, group = CREW)
    msg(CREW, MIRA, "Is the blur on those shots reversible?", min(94), false, group = CREW)
    msg(CREW, KAI, "Pixel destruction, not an overlay 😄", min(93), false, group = CREW)
    val crewSelf = min(90)
    msg(CREW, SELF, "Real-device pairing goes out tonight", crewSelf, true, group = CREW)
    markReadDelivered(CREW, SELF, crewSelf)
    repo.applyReaction(CREW, crewSelf, SELF, MIRA, "🎉", false)

    // — Note to self (the owner's demo lane) —
    msg(SELF, SELF, "Screenshot pipeline smoke test ✅", min(10), true)
    msg(SELF, SELF, "Buy oat milk", min(9), true)
    markReadDelivered(SELF, SELF, min(10)); markReadDelivered(SELF, SELF, min(9))

    // — Kai: a short live thread, and the one unread row (seen_at stays 0) —
    val kaiSelf1 = min(58); val kaiKai1 = min(55)
    msg(KAI, SELF, "Fan renders clean on the emulator", kaiSelf1, true)
    markReadDelivered(KAI, SELF, kaiSelf1)
    msg(KAI, KAI, "Ship it tonight?", kaiKai1, false)
    msg(KAI, KAI, "Ping me when the APK lands", min(1), false)

    // Pretend account. Device id 13: outside real Signal's allocation, unmistakable in prefs.
    val account = AppDeps.account
    account.aci = ACI.parseOrNull(SELF)
    account.deviceId = 13
    account.e164 = SELF_E164
    account.backgroundPollingEnabled = false // demo has no credentials; skip poll churn
    account.demoModeEnabled = true
  }

  private fun markReadDelivered(peer: String, sender: String, at: Long) {
    AppDeps.database.writableDatabase.execSQL(
      "UPDATE messages SET delivered_at = ?, read_at = ? WHERE peer = ? AND sender_aci = ? AND sent_at = ?",
      arrayOf(at + 1000, at + 2000, peer, sender, at.toString())
    )
  }
}
