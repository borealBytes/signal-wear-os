package com.wearosignal.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.wearosignal.app.AppDeps
import com.wearosignal.app.R
import com.wearosignal.app.messages.EnvelopeProcessor
import com.wearosignal.app.messages.GroupStateResolver
import com.wearosignal.app.messages.attachmentPlaceholder
import com.wearosignal.app.ui.MainActivity
import org.signal.core.util.logging.Log

/**
 * Pops message notifications on the watch (used only when the phone is disconnected).
 */
class NotificationPresenter(private val context: Context) {

  companion object {
    private val TAG = Log.tag(NotificationPresenter::class)
    private const val CHANNEL_ID = "messages"
    const val CHANNEL_CALLS = "calls"
    const val KEY_REPLY_TEXT = "reply_text"
    const val EXTRA_PEER = "peer"
    const val EXTRA_IS_GROUP = "is_group"
    const val EXTRA_NOTIFICATION_ID = "notification_id"
  }

  init {
    val channel = NotificationChannel(CHANNEL_ID, "Messages", NotificationManager.IMPORTANCE_HIGH).apply {
      enableVibration(true)
      description = "Signal messages received while away from phone"
    }
    val callsChannel = NotificationChannel(CHANNEL_CALLS, "Calls", NotificationManager.IMPORTANCE_MAX).apply {
      enableVibration(true)
      description = "Incoming Signal voice calls — the watch rings on its own"
    }
    context.getSystemService(NotificationManager::class.java).apply {
      createNotificationChannel(channel)
      createNotificationChannel(callsChannel)
    }
  }

  /** Incoming call heads-up (swo.15). The watch rings standalone; this is the glance when the app is away. */
  fun showIncomingCall(fromName: String) {
    try {
      val intent = android.content.Intent(context, Class.forName("com.wearosignal.app.ui.MainActivity")).apply {
        flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
      val pi = android.app.PendingIntent.getActivity(context, 0, intent,
        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE)
      context.getSystemService(NotificationManager::class.java).notify(7701, androidx.core.app.NotificationCompat.Builder(context, CHANNEL_CALLS)
        .setSmallIcon(R.drawable.ic_call)
        .setContentTitle(context.getString(R.string.call_incoming_title))
        .setContentText(fromName)
        .setCategory(android.app.Notification.CATEGORY_CALL)
        .setPriority(androidx.core.app.NotificationCompat.PRIORITY_MAX)
        .setContentIntent(pi)
        .setAutoCancel(true)
        .build())
    } catch (t: Throwable) {
      Log.w(TAG, "incoming-call notification failed", t)
    }
  }

  fun notify(messages: List<EnvelopeProcessor.IncomingMessage>, nameResolver: (String) -> String) {
    if (messages.isEmpty()) return
    if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
      Log.w(TAG, "Notification permission not granted")
      return
    }

    val contentIntent = PendingIntent.getActivity(
      context,
      0,
      Intent(context, MainActivity::class.java),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val manager = NotificationManagerCompat.from(context)

    messages
      // Own messages normally don't notify (the sending device already showed them).
      // The exception the owner asked for: NOTE-TO-SELF is a reminder, not a courtesy
      // echo — notify when the message's peer IS me. Mutes always win.
      .filterNot { (it.fromSelf && it.peer != AppDeps.account.aci?.toString()) || AppDeps.account.isChatMuted(it.peer) }
      .takeLast(5)
      .forEachIndexed { index, message ->
        val sender = nameResolver(message.senderAci)
        val fullTitle = message.groupId
          ?.let { groupId -> GroupStateResolver.cachedTitle(groupId)?.let { "$sender @ $it" } ?: "$sender (group)" }
          ?: sender
        val level = AppDeps.account.notificationPreview
        val showSender = AppDeps.account.showSenderForChat(message.peer) && (level == "full" || level == "sender")
        val showMessage = AppDeps.account.showMessageForChat(message.peer) && (level == "full" || level == "body")
        val displayTitle = if (showSender) fullTitle else context.getString(R.string.app_name)
        val displayBody = if (showMessage) {
          message.body.ifEmpty { attachmentPlaceholder(message.attachmentType) }
        } else {
          "New message"
        }
        val notificationId = (message.sentAt % Int.MAX_VALUE).toInt() + index
        val redactOnLock = AppDeps.account.lockscreenPrivacyEnabled
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
          .setSmallIcon(android.R.drawable.ic_dialog_email)
          .setContentTitle(displayTitle)
          .setContentText(displayBody)
          .setWhen(message.sentAt)
          .setContentIntent(contentIntent)
          .setAutoCancel(true)
          .setCategory(NotificationCompat.CATEGORY_MESSAGE)
          .setPriority(NotificationCompat.PRIORITY_HIGH)

        if (redactOnLock) {
          val publicVersion = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText("New message")
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()
          builder.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
          builder.setPublicVersion(publicVersion)
        } else {
          builder.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        }

        // Wear's native reply (voice/keyboard/canned) via RemoteInput; groups fan out on send.
        builder.addAction(buildReplyAction(message.peer, message.groupId != null, notificationId))

        manager.notify(notificationId, builder.build())
      }
  }

  private fun buildReplyAction(peer: String, isGroup: Boolean, notificationId: Int): NotificationCompat.Action {
    val remoteInput = RemoteInput.Builder(KEY_REPLY_TEXT)
      .setLabel("Reply")
      .setAllowFreeFormInput(true)
      .build()

    val intent = Intent(context, ReplyReceiver::class.java).apply {
      putExtra(EXTRA_PEER, peer)
      putExtra(EXTRA_IS_GROUP, isGroup)
      putExtra(EXTRA_NOTIFICATION_ID, notificationId)
    }
    val pendingIntent = PendingIntent.getBroadcast(
      context,
      notificationId,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
    )

    return NotificationCompat.Action.Builder(android.R.drawable.ic_menu_send, "Reply", pendingIntent)
      .addRemoteInput(remoteInput)
      .setAllowGeneratedReplies(true)
      .build()
  }
}