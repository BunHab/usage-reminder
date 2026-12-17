package com.vizzy.usagereminder.alarms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.vizzy.usagereminder.AppGraph

/**
 * Re-schedules alarms after reboot, app update, or clock/timezone changes, and kicks off a
 * refresh so stale state is corrected quickly.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in HANDLED_ACTIONS) return
        AppGraph.ensureInit(context.applicationContext)
        val graph = AppGraph
        if (graph.authRepository.currentCredential() == null) return
        graph.settingsStore.reload()
        graph.syncScheduler.ensurePeriodicSync()
        graph.alarmScheduler.rescheduleAll(
            graph.usageStore.load().windows,
            graph.settingsStore.settings.value,
        )
        graph.syncScheduler.enqueueImmediateSync()
    }

    private companion object {
        val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}
