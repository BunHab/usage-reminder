package com.vizzy.usagereminder

import android.app.Application

class UsageReminderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppGraph.ensureInit(this)
        val graph = AppGraph
        graph.notifier.ensureChannel()
        if (graph.authRepository.currentCredential() != null) {
            graph.syncScheduler.ensurePeriodicSync()
            graph.alarmScheduler.rescheduleAll(
                graph.usageStore.load().windows,
                graph.settingsStore.settings.value,
            )
        }
    }
}
