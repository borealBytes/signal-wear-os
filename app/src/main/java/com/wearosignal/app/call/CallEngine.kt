package com.wearosignal.app.call

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import com.wearosignal.app.AppDeps
import java.security.SecureRandom
import java.util.Optional
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.signal.libsignal.protocol.SignalProtocolAddress
import org.signal.libsignal.protocol.state.SessionStore
import org.signal.network.websocket.WebSocketRequestMessage
import org.signal.ringrtc.AudioConfig
import org.signal.ringrtc.CallId
import org.signal.ringrtc.CallManager
import org.signal.ringrtc.CallSummary
import org.signal.ringrtc.HttpHeader
import org.signal.ringrtc.Log as RtcLog
import org.signal.ringrtc.NetworkRoute
import org.signal.ringrtc.Remote
import org.signal.ringrtc.VideoConfig
import org.webrtc.EglBase
import org.webrtc.PeerConnection
import okio.ByteString.Companion.toByteString
import org.whispersystems.signalservice.api.messages.calls.AnswerMessage
import org.whispersystems.signalservice.api.messages.calls.BusyMessage
import org.whispersystems.signalservice.api.messages.calls.HangupMessage
import org.whispersystems.signalservice.api.messages.calls.IceUpdateMessage
import org.whispersystems.signalservice.api.messages.calls.OfferMessage
import org.whispersystems.signalservice.api.messages.calls.OpaqueMessage
import org.whispersystems.signalservice.api.messages.calls.SignalServiceCallMessage
import org.signal.core.models.ServiceId
import org.whispersystems.signalservice.api.push.SignalServiceAddress
import org.whispersystems.signalservice.internal.push.CallMessage
import java.time.Instant

/**
 * The peer identity token for a 1:1 call. ringrtc treats [Remote] as an app-owned opaque
 * key: we construct one, hand it to call()/receivedOffer(), and get the SAME contract back
 * in every callback (mirrors Signal-Android's app-side RemotePeer class).
 */
class PeerRemote(val aci: UUID) : Remote {
  override fun recipientEquals(other: Remote): Boolean = other is PeerRemote && other.aci == aci
  override fun toString() = "PeerRemote($aci)"
}

/** One active call, rendered by CallScreen. */
data class CallState(
  val active: Boolean = false,
  val outgoing: Boolean = true,
  val peerName: String = "",
  val connectedAtElapsedRealtime: Long = -1L,
  val muted: Boolean = false,
  val note: String? = null
) {
  val connected: Boolean get() = connectedAtElapsedRealtime >= 0L
}

/**
 * Real voice calls (swo.15) on ringrtc 2.x — fully STANDALONE, per owner ruling:
 * the watch is a linked device with its own credentials, fetches its own TURN
 * (GET /v1/calls/turn over its own authenticated websocket), pumps its own mic and
 * speaker, and signals through DataMessage.call envelopes on its own sender. The
 * paired phone is not involved at any point — calls work watch-to-anywhere.
 *
 * Outgoing choreography (verified against Signal-Android's OutgoingCallActionProcessor
 * and the ringrtc-android 2.75.0 jar):
 *   call(remote, AUDIO, null) -> onStartCall(callId) -> TURN fetch -> proceed(...)
 *   -> onSendOffer -> DataMessage.call{offer,opaque} -> onSendIceCandidates* ->
 *   receivedAnswer -> onCallEvent(REMOTE_CONNECTED).
 * Incoming: EnvelopeProcessor intercepts call envelopes and feeds receivedOffer() with
 * the sender's identity key from our session store; the UI rings; answer =
 * acceptCall + proceed, and the answer flows back through onSendAnswer.
 *
 * Threading: the CallManager JNI surface expects serialized use, so every entry point
 * and every Rust callback hop runs on [engineThread]; UI reads [latest].
 */
object CallEngine : CallManager.Observer {

  private const val TAG = "CallEngine"

  private val engineThread = Executors.newSingleThreadExecutor { r ->
    Thread(r, "SignalCall").apply { priority = Thread.MAX_PRIORITY }
  }

  @Volatile private var manager: CallManager? = null
  @Volatile private var initialized = false
  @Volatile private var egl: EglBase? = null
  @Volatile private var appContext: Context? = null

  private class Peer(val remote: PeerRemote, val aci: ServiceId, val name: String, val outgoing: Boolean) {
    @Volatile var callId: CallId? = null
    @Volatile var ice: List<PeerConnection.IceServer>? = null
    @Volatile var proceeded = false
  }

  @Volatile private var peer: Peer? = null

  private val _state = MutableStateFlow(CallState())
  val latest: StateFlow<CallState> = _state

  private val rtcLogger = object : RtcLog.Logger {
    override fun v(tag: String?, msg: String?, t: Throwable?) { Log.v(TAG, "$tag: $msg", t) }
    override fun d(tag: String?, msg: String?, t: Throwable?) { Log.d(TAG, "$tag: $msg", t) }
    override fun i(tag: String?, msg: String?, t: Throwable?) { Log.i(TAG, "$tag: $msg", t) }
    override fun w(tag: String?, msg: String?, t: Throwable?) { Log.w(TAG, "$tag: $msg", t) }
    override fun e(tag: String?, msg: String?, t: Throwable?) { Log.e(TAG, "$tag: $msg", t) }
  }

  /** Idempotent: load the native engine and create the CallManager for our own identity. */
  fun ensure(context: Context): CallManager? = synchronized(this) {
    manager?.let { return it }
    appContext = context.applicationContext
    try {
      val headers = mapOf(
        // Basic auth for CallManager's internal HTTP (svr2/key-transparency proxy lane).
        "authorization" to ("Basic " + Base64.encodeToString(
          (AppDeps.account.aci.toString() + ":" + AppDeps.account.password).toByteArray(), Base64.NO_WRAP))
      )
      CallManager.initialize(context.applicationContext, rtcLogger, headers)
      egl = EglBase.create()
      initialized = true
    } catch (t: Throwable) {
      Log.e(TAG, "CallManager.initialize failed (ringrtc natives missing on this ABI?)", t)
      return null
    }
    return try {
      val cm = CallManager.createCallManager(this) ?: return null
      cm.setSelfUuid(UUID.fromString(AppDeps.account.aci.toString()))
      manager = cm
      Log.i(TAG, "CallManager live for ${AppDeps.account.aci} device ${AppDeps.account.deviceId}")
      cm
    } catch (t: Throwable) {
      Log.e(TAG, "createCallManager failed", t)
      null
    }
  }

  // ---- Outgoing -----------------------------------------------------------

  /** Dial [aciString] (1:1 thread peer; [name] for the UI). Returns false if unavailable. */
  fun placeCall(context: Context, aciString: String, name: String): Boolean {
    val cm = ensure(context) ?: return false
    val uuid = runCatching { UUID.fromString(aciString) }.getOrNull() ?: return false
    engine {
      if (peer != null) { Log.i(TAG, "busy: a call is already active"); return@engine }
      val sid = ServiceId.parseOrNull(aciString) ?: return@engine
      val p = Peer(PeerRemote(uuid), sid, name, true)
      peer = p
      _state.value = CallState(active = true, outgoing = true, peerName = name)
      try {
        cm.call(p.remote, CallManager.CallMediaType.AUDIO_CALL, 0)
      } catch (t: Throwable) {
        Log.e(TAG, "call() failed", t)
        teardown("Call failed")
      }
    }
    return true
  }

  /** Answer a ringing incoming call. */
  fun answer(context: Context) = engine {
    val cm = ensure(context) ?: return@engine
    val p = peer ?: return@engine
    stopRing()
    try {
      p.callId?.let { cm.acceptCall(it) }
      proceedIfReady(cm, p)
      _state.value = _state.value.copy(peerName = p.name)
    } catch (t: Throwable) {
      Log.e(TAG, "answer failed", t)
      teardown("Answer failed")
    }
  }

  /** Reject a ringing incoming call (peer sees DECLINED). */
  fun decline() = engine {
    val p = peer
    if (p != null) {
      p.callId?.let {
        runCatching { sendCallMessage(p, SignalServiceCallMessage.forHangup(HangupMessage(it.longValue(), HangupMessage.Type.DECLINED, AppDeps.account.deviceId), null)) }
      }
      runCatching { manager?.hangup() }
    }
    teardown("Declined")
  }

  /** End the current call (NORMAL hangup via Rust → onSendHangup). */
  fun hangup() = engine {
    runCatching { manager?.hangup() }
    teardown("Ended")
  }

  fun setMuted(muted: Boolean) = engine {
    runCatching { manager?.setAudioEnable(!muted) }
    _state.value = _state.value.copy(muted = muted)
  }

  // ---- Receive lane (called from EnvelopeProcessor on the poll thread) ----

  fun onCallMessage(sender: ServiceId, deviceId: Int, call: CallMessage, serverReceived: Long, serverDelivered: Long) = engine {
    val cm = manager ?: return@engine
    val remote = PeerRemote(UUID.fromString(sender.toString()))
    val ageSec = ((serverDelivered - serverReceived) / 1000L).coerceAtLeast(0L)
    try {
      call.opaque?.let { op ->
        // Unified opaque signaling lane: the blob carries its own type + callId.
        cm.receivedCallMessage(UUID.fromString(sender.toString()), deviceId, 0,
          op.data_?.toByteArray() ?: ByteArray(0), ageSec)
        return@engine
      }
      call.offer?.let { offer ->
        val id = CallId(offer.id!!)
        val mediaType = if (offer.type == CallMessage.Offer.Type.OFFER_VIDEO_CALL)
          CallManager.CallMediaType.VIDEO_CALL else CallManager.CallMediaType.AUDIO_CALL
        val mine = peer
        if (mine != null && mine.callId == id) {
          cm.receivedOffer(id, mine.remote, deviceId, offer.opaque?.toByteArray() ?: ByteArray(0),
            ageSec, mediaType, AppDeps.account.deviceId, remoteIdentityBytes(sender, deviceId), localIdentityBytes())
          return@engine
        }
        if (mine != null) {
          // Glare / second line: not this slice; drop (peer retries or sees busy elsewhere).
          Log.i(TAG, "offer while another call is active — ignored")
          return@engine
        }
        val name = threadName(sender.toString())
        val p = Peer(remote, sender, name, false)
        p.callId = id
        peer = p
        cm.receivedOffer(id, p.remote, deviceId, offer.opaque?.toByteArray() ?: ByteArray(0),
          ageSec, mediaType, AppDeps.account.deviceId, remoteIdentityBytes(sender, deviceId), localIdentityBytes())
        _state.value = CallState(active = true, outgoing = false, peerName = name)
        fetchTurn(p)
        startRing()
        AppDeps.notifier.showIncomingCall(name)
      }
      call.answer?.let { a ->
        val p = peer ?: return@let
        cm.receivedAnswer(CallId(a.id!!), p.remote, deviceId, a.opaque?.toByteArray() ?: ByteArray(0),
          remoteIdentityBytes(sender, deviceId), localIdentityBytes())
      }
      call.iceUpdate?.takeIf { it.isNotEmpty() }?.let { ups ->
        val p = peer ?: return@let
        cm.receivedIceCandidates(CallId(ups[0].id!!), p.remote, deviceId, ups.mapNotNull { it.opaque?.toByteArray() })
      }
      call.hangup?.let { h ->
        val p = peer ?: return@let
        cm.receivedHangup(CallId(h.id!!), p.remote, deviceId,
          when (h.type) {
            CallMessage.Hangup.Type.HANGUP_ACCEPTED -> CallManager.HangupType.ACCEPTED
            CallMessage.Hangup.Type.HANGUP_DECLINED -> CallManager.HangupType.DECLINED
            CallMessage.Hangup.Type.HANGUP_BUSY -> CallManager.HangupType.BUSY
            CallMessage.Hangup.Type.HANGUP_NEED_PERMISSION -> CallManager.HangupType.NEED_PERMISSION
            else -> CallManager.HangupType.NORMAL
          }, h.deviceId)
      }
      call.busy?.let { b ->
        val p = peer ?: return@let
        cm.receivedBusy(CallId(b.id!!), p.remote, deviceId)
      }
    } catch (t: Throwable) {
      Log.e(TAG, "onCallMessage failed", t)
    }
  }

  // ---- CallManager.Observer (hop onto the engine thread) -------------------

  override fun onStartCall(remote: Remote, callId: CallId, broadcast: Boolean, mediaType: CallManager.CallMediaType) = engine {
    val p = peer ?: return@engine
    if (!p.remote.recipientEquals(remote)) return@engine
    p.callId = callId
    fetchTurn(p)
  }

  override fun onCallEnded(remote: Remote, reason: CallManager.CallEndReason, summary: CallSummary) = engine {
    teardown(when (reason) {
      CallManager.CallEndReason.REMOTE_HANGUP, CallManager.CallEndReason.LOCAL_HANGUP -> "Call ended"
      CallManager.CallEndReason.REMOTE_HANGUP_DECLINED -> "Declined"
      CallManager.CallEndReason.REMOTE_BUSY -> "Busy"
      CallManager.CallEndReason.TIMEOUT -> "No answer"
      CallManager.CallEndReason.ICE_FAILED_WHILE_CONNECTING,
      CallManager.CallEndReason.CONNECTION_FAILURE,
      CallManager.CallEndReason.ICE_FAILED_AFTER_CONNECTED -> "Call dropped (network)"
      else -> "Call ended ($reason)"
    })
  }

  override fun onCallEvent(remote: Remote, event: CallManager.CallEvent) = engine {
    if (peer == null) return@engine
    when (event) {
      CallManager.CallEvent.LOCAL_RINGING, CallManager.CallEvent.REMOTE_RINGING ->
        _state.value = _state.value.copy(note = "ringing")
      CallManager.CallEvent.REMOTE_CONNECTED -> {
        _state.value = _state.value.copy(connectedAtElapsedRealtime = SystemClock.elapsedRealtime(), note = null)
        inCallBeep()
      }
      CallManager.CallEvent.REMOTE_AUDIO_ENABLE -> _state.value = _state.value.copy(note = null)
      CallManager.CallEvent.REMOTE_AUDIO_DISABLE -> _state.value = _state.value.copy(note = "remote muted")
      else -> Unit
    }
  }

  override fun onSendOffer(callId: CallId, remote: Remote, remoteDevice: Int?, broadcast: Boolean, opaque: ByteArray, mediaType: CallManager.CallMediaType) = engine {
    val p = peer ?: return@engine
    sendCallMessage(p, SignalServiceCallMessage.forOffer(
      OfferMessage(callId.longValue(),
        if (mediaType == CallManager.CallMediaType.VIDEO_CALL) OfferMessage.Type.VIDEO_CALL else OfferMessage.Type.AUDIO_CALL,
        opaque),
      remoteDevice))
  }

  override fun onSendAnswer(callId: CallId, remote: Remote, remoteDevice: Int?, broadcast: Boolean, opaque: ByteArray) = engine {
    val p = peer ?: return@engine
    sendCallMessage(p, SignalServiceCallMessage.forAnswer(AnswerMessage(callId.longValue(), opaque), remoteDevice))
  }

  override fun onSendIceCandidates(callId: CallId, remote: Remote, remoteDevice: Int?, broadcast: Boolean, opaqueCandidates: List<ByteArray>) = engine {
    val p = peer ?: return@engine
    sendCallMessage(p, SignalServiceCallMessage.forIceUpdates(opaqueCandidates.map { IceUpdateMessage(callId.longValue(), it) }, remoteDevice))
  }

  override fun onSendHangup(callId: CallId, remote: Remote, remoteDevice: Int?, broadcast: Boolean, type: CallManager.HangupType, reasonDeviceId: Int?) = engine {
    val p = peer ?: return@engine
    val t = when (type) {
      CallManager.HangupType.ACCEPTED -> HangupMessage.Type.ACCEPTED
      CallManager.HangupType.DECLINED -> HangupMessage.Type.DECLINED
      CallManager.HangupType.BUSY -> HangupMessage.Type.BUSY
      CallManager.HangupType.NEED_PERMISSION -> HangupMessage.Type.NEED_PERMISSION
      else -> HangupMessage.Type.NORMAL
    }
    sendCallMessage(p, SignalServiceCallMessage.forHangup(HangupMessage(callId.longValue(), t, AppDeps.account.deviceId), remoteDevice ?: reasonDeviceId))
  }

  override fun onSendBusy(callId: CallId, remote: Remote, remoteDevice: Int?, broadcast: Boolean) = engine {
    val p = peer ?: return@engine
    sendCallMessage(p, SignalServiceCallMessage.forBusy(BusyMessage(callId.longValue()), remoteDevice))
  }

  override fun onSendCallMessage(recipient: UUID, opaque: ByteArray, urgency: CallManager.CallMessageUrgency) = engine {
    val p = peer ?: return@engine
    sendCallMessage(p, SignalServiceCallMessage.forOpaque(OpaqueMessage(opaque,
      if (urgency == CallManager.CallMessageUrgency.HANDLE_IMMEDIATELY)
        OpaqueMessage.Urgency.HANDLE_IMMEDIATELY else OpaqueMessage.Urgency.DROPPABLE), null))
  }

  override fun onSendHttpRequest(requestId: Long, url: String, method: CallManager.HttpMethod, headers: MutableList<HttpHeader>?, body: ByteArray?) = engine {
    // Rust's own HTTP lane (svr2 DRED, key transparency): relay verbatim over our
    // unauthenticated chat websocket — the headers carry the credentials.
    try {
      val req = WebSocketRequestMessage(
        verb = method.name,
        path = url,
        body = body?.toByteString(),
        headers = headers?.map { "${it.getName()}: ${it.getValue()}" } ?: emptyList(),
        id = SecureRandom().nextLong()
      )
      val resp = AppDeps.net.unauthWebSocket.request(req).blockingGet()
      manager?.receivedHttpResponse(requestId, resp.status, (resp.body ?: "").toByteArray())
    } catch (t: Throwable) {
      Log.w(TAG, "call http proxy failed for $url", t)
      runCatching { manager?.httpRequestFailed(requestId) }
    }
  }

  override fun onNetworkRouteChanged(remote: Remote?, networkRoute: NetworkRoute) = Unit
  override fun onAudioLevels(remote: Remote?, levelInputDb: Int, levelOutputDb: Int) = Unit
  override fun onLowBandwidthForVideo(remote: Remote?, degraded: Boolean) = Unit
  override fun onCallConcluded(remote: Remote) = Unit
  override fun onSendCallMessageToGroup(groupId: ByteArray, senderSignature: ByteArray, urgency: CallManager.CallMessageUrgency, destinations: MutableList<UUID>) = Unit
  override fun onSendCallMessageToAdhocGroup(opaque: ByteArray, urgency: CallManager.CallMessageUrgency, expiration: Instant?, destinations: MutableMap<UUID, ByteArray>) = Unit
  override fun onGroupCallRingUpdate(groupId: ByteArray, intercallId: Long, callerId: UUID, ringUpdate: CallManager.RingUpdate?) = Unit

  // ---- internals -----------------------------------------------------------

  private val NO_SINK = org.webrtc.VideoSink { }
  private val NO_CAMERA = object : org.signal.ringrtc.CameraControl {
    override fun hasCapturer(): Boolean = false
    override fun initCapturer(observer: org.webrtc.CapturerObserver) {}
    override fun setEnabled(enabled: Boolean) {}
    override fun flip() {}
    override fun setOrientation(orientation: Int?) {}
  }

  private fun engine(body: () -> Unit) {
    engineThread.execute {
      try { body() } catch (t: Throwable) { Log.e(TAG, "engine task failed", t) }
    }
  }

  private fun sendCallMessage(p: Peer, message: SignalServiceCallMessage) {
    try {
      // Identified (never sealed) sends from our own linked-device identity — doctrine.
      AppDeps.net.messageSender.sendCallMessage(SignalServiceAddress(p.aci), null, message)
    } catch (t: Throwable) {
      Log.w(TAG, "sendCallMessage failed", t)
    }
  }

  private fun threadName(peerKey: String): String {
    return AppDeps.database.readableDatabase.rawQuery(
      "SELECT name FROM threads WHERE peer = ? LIMIT 1", arrayOf(peerKey)
    ).use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: peerKey.take(8)
  }

  /** GET /v1/calls/turn on our own authenticated websocket — standalone, no phone. */
  private fun fetchTurn(p: Peer) {
    try {
      val req = WebSocketRequestMessage(
        verb = "GET", path = "/v1/calls/turn", headers = emptyList(), id = SecureRandom().nextLong())
      val resp = AppDeps.net.authWebSocket.request(req).blockingGet()
      if (resp.status != 200 || resp.body == null) {
        teardown("TURN unreachable (${resp.status})")
        return
      }
      val urls = ArrayList<String>()
      val key = "\"urls\":["
      var from = resp.body.indexOf(key)
      if (from >= 0) {
        from += key.length
        val to = resp.body.indexOf("]", from)
        if (to > from) for (part in resp.body.substring(from, to).split(",")) {
          val s = part.trim().trim('"'); if (s.isNotEmpty()) urls.add(s)
        }
      }
      fun field(name: String): String? {
        val k = "\"$name\":\""; val i = resp.body.indexOf(k); if (i < 0) return null
        val s = i + k.length; val e = resp.body.indexOf('"', s); return if (e > s) resp.body.substring(s, e) else null
      }
      if (urls.isEmpty()) { teardown("TURN returned no urls"); return }
      p.ice = urls.map {
        PeerConnection.IceServer.builder(it)
          .setUsername(field("username") ?: "")
          .setPassword(field("password") ?: "")
          .createIceServer()
      }
      manager?.let { proceedIfReady(it, p) }
    } catch (t: Throwable) {
      Log.e(TAG, "TURN fetch failed", t)
      teardown("TURN unreachable")
    }
  }

  private fun proceedIfReady(cm: CallManager, p: Peer) {
    val id = p.callId ?: return
    val ice = p.ice ?: return
    if (p.proceeded) return
    p.proceeded = true
    val ctx = appContext ?: return
    val audio = AudioConfig().apply {
      // Software AEC/NS keep the watch speaker from echoing itself on the wrist.
      useSoftwareAec = true
      useSoftwareNs = true
    }
    cm.proceed(id, ctx, egl!!, audio, VideoConfig(), NO_SINK, NO_SINK, NO_CAMERA, ice,
      true, CallManager.DataMode.LOW, 1000, 0, false, 0)
  }

  private fun teardown(reason: String) {
    stopRing()
    peer = null
    _state.value = CallState(active = false, note = reason)
    Log.i(TAG, "teardown: $reason")
  }

  private fun remoteIdentityBytes(sender: ServiceId, deviceId: Int): ByteArray = runCatching {
    val store = AppDeps.aciProtocolStore as SessionStore
    @Suppress("UNCHECKED_CAST")
    val rec = (store.javaClass.getMethod("loadSession", SignalProtocolAddress::class.java)
      .invoke(store, SignalProtocolAddress(sender.toString(), deviceId)) as Optional<Any>).orElse(null)
    rec?.javaClass?.getMethod("getRemoteIdentityKey")?.let { m ->
      (m.invoke(rec) as org.signal.libsignal.protocol.IdentityKey).publicKey.serialize()
    } ?: ByteArray(0)
  }.getOrElse {
    runCatching { AppDeps.account.aciIdentityKeyPair?.publicKey?.serialize() ?: ByteArray(0) }.getOrDefault(ByteArray(0))
  }

  private fun localIdentityBytes(): ByteArray =
    AppDeps.account.aciIdentityKeyPair?.publicKey?.serialize() ?: ByteArray(0)

  // ---- ring tones (watch speaker; owner hears on hardware) -----------------

  private fun startRing() {
    engine {
      stopRing()
      ringThread = thread(name = "CallRing") {
        try {
          val gen = ToneGenerator(AudioManager.STREAM_ALARM, 80).also { toneGen = it }
          while (!Thread.interrupted()) {
            // Two short pips, then pause: classic incoming-call pattern.
            gen.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 400)
            Thread.sleep(1600)
          }
        } catch (_: InterruptedException) {
        } catch (t: Throwable) {
          Log.w(TAG, "ring tone failed", t)
        } finally {
          runCatching { toneGen?.release() }
          toneGen = null
        }
      }
    }
  }

  @Volatile private var ringThread: Thread? = null
  @Volatile private var toneGen: ToneGenerator? = null

  private fun stopRing() {
    ringThread?.interrupt()
    ringThread = null
  }

  private fun inCallBeep() {
    thread(name = "CallBeep") {
      runCatching {
        val gen = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 70)
        gen.startTone(ToneGenerator.TONE_PROP_BEEP, 200)
        Thread.sleep(400)
        gen.release()
      }
    }
  }
}