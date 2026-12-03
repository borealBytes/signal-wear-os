package com.wearosignal.app.receive

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.wearosignal.app.AppDeps
import com.wearosignal.app.poll.Poller
import com.wearosignal.app.ui.MainActivity
import com.wearosignal.app.tile.Glanceables
import org.signal.core.util.logging.Log

/**
 * swo.28 (owner: "we should have that as an option in settings because that's going to
 * drain battery... I want to have both options"): the OPT-IN instant-receive mode.
 *
 * Pull mode (default) = PollScheduler alarms + WorkManager; messages wait up to the
 * poll interval. Push mode (this service) = the authenticated websocket stays open
 * with the server's keep-alive token, envelopes land and are processed/ack'd/notified
 * within a second, exactly like Signal Android's receive service. The tradeoff is a
 * held radio — spelled out on the Settings toggle.
 *
 * While alive, [com.wearosignal.app.poll.Poller] skips its own drain (we own the
 * socket) but still runs maintenance: profiles, attachments, retention. Alarms stay
 * scheduled as the safety net for socket loss we haven't noticed yet.
 */
class ReceiveService : Service() {

  companion object {
    private val TAG = Log.tag(ReceiveService::class)
    private const val CHANNEL = "swo_receive"
    private const val NOTIF_ID = 7702

    @Volatile var alive = false
      private set

    fun start(context: Context) {
      val i = Intent(context, ReceiveService::class.java)
      try { context.startForegroundService(i) } catch (t: Throwable) { Log.w(TAG, "start failed", t) }
    }

    fun stop(context: Context) { context.stopService(Intent(context, ReceiveService::class.java)) }
  }

  @Volatile private var running = false
  private var thread: Thread? = null

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (!AppDeps.account.isLinked) return START_NOT_STICKY
    val manager = getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(
      NotificationChannel(CHANNEL, "Instant receive", NotificationManager.IMPORTANCE_MIN).apply {
        description = "Kept while Signal is watched live (Settings → Instant receive)"
        setShowBadge(false)
      }
    )
    val content = PendingIntent.getActivity(
      this, 0, Intent(this, MainActivity::class.java),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
    val notification: Notification = NotificationCompat.Builder(this, CHANNEL)
      .setSmallIcon(android.R.drawable.ic_dialog_email)
      .setContentTitle("Signal")
      .setContentText("Watching Signal — instant")
      .setContentIntent(content)
      .setOngoing(true)
      .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
      .build()
    startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    alive = true

    if (thread?.isAlive != true) {
      running = true
      thread = Thread(::loop, "swo-receive").apply { isDaemon = true; start() }
    }
    return START_STICKY
  }

  private fun loop() {
    var backoffMs = 5_000L
    while (running && AppDeps.account.receivePushEnabled) {
      try {
        val got = AppDeps.retriever.receiveBatch()
        backoffMs = 5_000L
        if (got.isNotEmpty()) {
          AppDeps.notifier.notify(got) { aci -> Poller.resolveName(aci) }
          Glanceables.requestUpdate(AppDeps.context)
        }
      } catch (t: Throwable) {
        if (!running) break
        Log.w(TAG, "receive socket dropped; backoff ${backoffMs / 1000}s", t)
        AppDeps.retriever.endReceiveLoop()   // fresh socket next round
        try { Thread.sleep(backoffMs) } catch (_: InterruptedException) { break }
        backoffMs = (backoffMs * 2).coerceAtMost(120_000L)
      }
    }
    AppDeps.retriever.endReceiveLoop()
    alive = false
    stopSelf()
  }

  override fun onDestroy() {
    running = false
    alive = false
    thread?.interrupt()
    super.onDestroy()
  }
}
