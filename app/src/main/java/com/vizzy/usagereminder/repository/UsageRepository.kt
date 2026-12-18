package com.vizzy.usagereminder.repository

import com.vizzy.usagereminder.alarms.ResetAlarmScheduler
import com.vizzy.usagereminder.data.CodexUsageParser
import com.vizzy.usagereminder.data.SettingsStore
import com.vizzy.usagereminder.data.UsageSnapshot
import com.vizzy.usagereminder.data.UsageStateMachine
import com.vizzy.usagereminder.data.UsageStore
import com.vizzy.usagereminder.data.WindowKind
import com.vizzy.usagereminder.data.WindowState
import com.vizzy.usagereminder.network.CodexApi
import com.vizzy.usagereminder.network.UsageFetchResult
import com.vizzy.usagereminder.notifications.ResetNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

sealed interface SyncOutcome {
    data object Success : SyncOutcome
    data object SignedOut : SyncOutcome
    data class Failure(val message: String, val transient: Boolean) : SyncOutcome
}

class UsageRepository(
    private val api: CodexApi,
    private val authRepository: CodexAuthRepository,
    private val usageStore: UsageStore,
    private val settingsStore: SettingsStore,
    private val notifier: ResetNotifier,
    private val alarmScheduler: ResetAlarmScheduler,
    private val onWidgetsChanged: () -> Unit = {},
    private val isAppInForeground: () -> Boolean = { false },
) {
    private val syncMutex = Mutex()
    private val _snapshot = MutableStateFlow(usageStore.load())
    val snapshot: StateFlow<UsageSnapshot> = _snapshot.asStateFlow()

    /**
     * Fetches usage and applies it to widgets, alarms, and reset detection. Set [notifyResets]
     * to false for user-facing syncs (app open, manual refresh, sign-in): the user already sees
     * the updated usage, and reset events are still marked handled so background syncs do not
     * alert for the same reset later.
     */
    suspend fun sync(notifyResets: Boolean = true): SyncOutcome =
        syncMutex.withLock { doSync(notifyResets) }

    fun reloadSnapshot() {
        _snapshot.value = usageStore.load()
        notifyWidgetsChanged()
    }

    /** Clears a stale error banner after a fresh sign-in, before the first sync completes. */
    fun clearError() {
        val updated = usageStore.update { if (it.lastError == null) it else it.copy(lastError = null) }
        _snapshot.value = updated
    }

    /** Cancels alarms and wipes all stored usage data. Used for explicit sign-out. */
    fun clearAll() {
        alarmScheduler.cancelAll()
        val cleared = usageStore.update { UsageSnapshot() }
        _snapshot.value = cleared
        notifyWidgetsChanged()
    }

    /** Re-schedules alarms from the last known state (after settings or permissions change). */
    fun rescheduleAlarms() {
        val snapshot = usageStore.load()
        alarmScheduler.rescheduleAll(snapshot.windows, settingsStore.settings.value)
    }

    private suspend fun doSync(notifyResets: Boolean): SyncOutcome {
        if (authRepository.currentCredential() == null) return SyncOutcome.SignedOut
        return try {
            var credential = authRepository.getValidAccessToken()
            var result = api.fetchUsage(credential.accessToken, credential.accountId)
            if (result is UsageFetchResult.Unauthorized) {
                credential = authRepository.getValidAccessToken(
                    forceRefresh = true,
                    refreshReason = CodexAuthRepository.REASON_UNAUTHORIZED,
                )
                result = api.fetchUsage(credential.accessToken, credential.accountId)
                if (result is UsageFetchResult.Unauthorized) {
                    authRepository.signOut()
                    return handleSessionExpired()
                }
            }
            when (result) {
                is UsageFetchResult.Success -> applyUsage(result.body, notifyResets)
                is UsageFetchResult.Unauthorized -> {
                    authRepository.signOut()
                    handleSessionExpired()
                }
                is UsageFetchResult.HttpError -> recordFailure(
                    message = if (result.status == 429) {
                        "Usage service is rate limiting requests. Will retry automatically."
                    } else {
                        "Usage service returned HTTP ${result.status}."
                    },
                    transient = result.status >= 500 || result.status == 429,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: SessionExpiredException) {
            handleSessionExpired()
        } catch (e: IOException) {
            recordFailure(e.message ?: "Network error. Will retry automatically.", transient = true)
        } catch (e: Exception) {
            recordFailure(e.message ?: "Something went wrong while refreshing usage.", transient = false)
        }
    }

    private fun handleSessionExpired(): SyncOutcome {
        alarmScheduler.cancelAll()
        val updated = usageStore.update { it.copy(lastError = SESSION_EXPIRED_MESSAGE) }
        _snapshot.value = updated
        notifyWidgetsChanged()
        return SyncOutcome.SignedOut
    }

    private fun recordFailure(message: String, transient: Boolean): SyncOutcome.Failure {
        val updated = usageStore.update { it.copy(lastError = message) }
        _snapshot.value = updated
        // Re-render even when offline so a passed reset time stops showing a stale clock.
        notifyWidgetsChanged()
        return SyncOutcome.Failure(message, transient)
    }

    private fun applyUsage(body: String, notifyResets: Boolean): SyncOutcome {
        // Guard against a sync that was already in flight when the user signed out.
        if (authRepository.currentCredential() == null) return SyncOutcome.SignedOut
        val now = System.currentTimeMillis()
        val parsed = CodexUsageParser.parse(body, now)
        val settings = settingsStore.settings.value
        val events = mutableListOf<com.vizzy.usagereminder.data.ResetEvent>()
        val credential = authRepository.currentCredential()

        val updated = usageStore.update { prev ->
            val windows = prev.windows.toMutableMap()
            for (kind in WindowKind.entries) {
                val observation = parsed.windows[kind] ?: continue
                val reduction = UsageStateMachine.reduce(kind, windows[kind], observation, now)
                windows[kind] = reduction.state
                reduction.event?.let { events += it }
            }
            prev.copy(
                planType = parsed.planType ?: prev.planType ?: credential?.planType,
                email = prev.email ?: credential?.email,
                windows = windows,
                resetCredits = parsed.resetCredits ?: prev.resetCredits,
                lastUpdatedAtMs = now,
                lastError = null,
            )
        }
        _snapshot.value = updated
        notifyWidgetsChanged()
        authRepository.updatePlanType(parsed.planType)
        alarmScheduler.rescheduleAll(updated.windows, settings, now)

        // UI-triggered syncs and anything while the app is visible stay silent: the user can
        // already see the fresh usage on screen. Events are still recorded by the state machine
        // (notifiedResetAtMs), so later background syncs will not alert for the same reset.
        if (notifyResets && !isAppInForeground()) {
            for (event in events) {
                if (!settings.isEnabled(event.kind)) continue
                if (!UsageStateMachine.shouldNotify(event, settings.onlyWhenLimitHit)) continue
                notifier.notifyReset(event.kind)
            }
        }
        return SyncOutcome.Success
    }

    private fun notifyWidgetsChanged() {
        // Widget rendering must never make a sync fail.
        try {
            onWidgetsChanged()
        } catch (_: Exception) {
        }
    }

    companion object {
        const val SESSION_EXPIRED_MESSAGE = "Your ChatGPT session has expired. Please sign in again."
    }
}
