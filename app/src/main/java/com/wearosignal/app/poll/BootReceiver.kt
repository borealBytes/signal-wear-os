package com.wearosignal.app.poll

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Restores the poll schedule after reboot. */
class BootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
      PollScheduler.scheduleNext(context)
      // swo.28: resume instant receive across reboots when the owner opted in.
      if (com.wearosignal.app.AppDeps.account.isLinked &&
          com.wearosignal.app.AppDeps.account.receivePushEnabled) {
        com.wearosignal.app.receive.ReceiveService.start(context)
      }
    }
  }
}
