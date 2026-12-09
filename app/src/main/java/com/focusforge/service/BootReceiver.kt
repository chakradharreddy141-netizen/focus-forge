package com.focusforge.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.focusforge.worker.ServiceWatchdogWorker

/**
 * Restarts the foreground protection service and reschedules watchdog after reboot or app update.
 * Includes OEM QUICKBOOT_POWERON action for fast-boot devices.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action in listOf(
                Intent.ACTION_BOOT_COMPLETED,
                "android.intent.action.QUICKBOOT_POWERON",
                Intent.ACTION_LOCKED_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED
            )
        ) {
            Log.d("BootReceiver", "System event $action - reviving FocusForge protection")
            runCatching {
                context.startForegroundService(Intent(context, BlockForegroundService::class.java))
            }
            runCatching {
                context.startForegroundService(
                    Intent(context, FocusTimerService::class.java)
                        .setAction(FocusTimerService.ACTION_RESTORE)
                )
            }
            ServiceWatchdogWorker.schedule(context)
        }
    }
}
