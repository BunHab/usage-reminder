package com.vizzy.usagereminder.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vizzy.usagereminder.AppGraph
import com.vizzy.usagereminder.data.AppSettings
import com.vizzy.usagereminder.data.StoredCredential
import com.vizzy.usagereminder.data.UsageSnapshot
import com.vizzy.usagereminder.network.CodexApiException
import com.vizzy.usagereminder.network.DeviceCode
import com.vizzy.usagereminder.network.DevicePollResult
import com.vizzy.usagereminder.repository.SessionExpiredException
import com.vizzy.usagereminder.repository.SyncOutcome
import com.vizzy.usagereminder.repository.UsageRepository
import com.vizzy.usagereminder.widget.UsageWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException

enum class Screen { HOME, SIGN_IN, SETTINGS }

data class SignInUiState(
    val inProgress: Boolean = false,
    val deviceCode: DeviceCode? = null,
    val error: String? = null,
)

data class AppUiState(
    val screen: Screen = Screen.HOME,
    val credential: StoredCredential? = null,
    val snapshot: UsageSnapshot = UsageSnapshot(),
    val settings: AppSettings = AppSettings(),
    val refreshing: Boolean = false,
    val signIn: SignInUiState = SignInUiState(),
    val message: String? = null,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = AppGraph

    private val _screen = MutableStateFlow(Screen.HOME)
    private val _refreshing = MutableStateFlow(false)
    private val _signIn = MutableStateFlow(SignInUiState())
    private val _message = MutableStateFlow<String?>(null)

    private var signInJob: Job? = null

    val uiState: StateFlow<AppUiState> = combine(
        _screen,
        graph.authRepository.credential,
        graph.usageRepository.snapshot,
        graph.settingsStore.settings,
        combine(_refreshing, _signIn, _message) { refreshing, signIn, message ->
            Triple(refreshing, signIn, message)
        },
    ) { screen, credential, snapshot, settings, (refreshing, signIn, message) ->
        AppUiState(
            screen = screen,
            credential = credential,
            snapshot = snapshot,
            settings = settings,
            refreshing = refreshing,
            signIn = signIn,
            message = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppUiState(
            credential = graph.authRepository.currentCredential(),
            snapshot = graph.usageRepository.snapshot.value,
            settings = graph.settingsStore.settings.value,
        ),
    )

    init {
        if (graph.authRepository.currentCredential() != null) {
            graph.syncScheduler.ensurePeriodicSync()
            refresh()
        }
    }

    fun navigate(screen: Screen) {
        _screen.value = screen
    }

    fun showMessage(message: String) {
        _message.value = message
    }

    fun consumeMessage() {
        _message.value = null
    }

    fun refresh() {
        if (graph.authRepository.currentCredential() == null) return
        viewModelScope.launch {
            _refreshing.value = true
            try {
                val outcome = graph.usageRepository.sync()
                if (outcome is SyncOutcome.Failure && outcome.message != UsageRepository.SESSION_EXPIRED_MESSAGE) {
                    _message.value = outcome.message
                }
            } finally {
                _refreshing.value = false
            }
        }
    }

    fun beginSignIn() {
        signInJob?.cancel()
        _signIn.value = SignInUiState(inProgress = true)
        _screen.value = Screen.SIGN_IN
        signInJob = viewModelScope.launch {
            try {
                val code = graph.authRepository.requestDeviceCode()
                _signIn.value = SignInUiState(inProgress = true, deviceCode = code)
                val pollIntervalMs = code.intervalSeconds * 1000L + 3_000L
                val deadline = System.currentTimeMillis() + (code.expiresInSeconds ?: DEFAULT_CODE_LIFETIME_SECONDS) * 1000L
                var polls = 0
                while (isActive && polls < MAX_POLLS && System.currentTimeMillis() < deadline) {
                    delay(if (polls == 0) minOf(pollIntervalMs, 5_000L) else pollIntervalMs)
                    when (val result = graph.authRepository.pollDeviceToken(code.deviceAuthId, code.userCode)) {
                        DevicePollResult.Pending -> polls++
                        is DevicePollResult.Authorized -> {
                            graph.authRepository.completeSignIn(result.authorizationCode, result.codeVerifier)
                            onSignedIn()
                            return@launch
                        }
                    }
                }
                _signIn.value = SignInUiState(error = "The sign-in code expired. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: SessionExpiredException) {
                _signIn.value = SignInUiState(error = e.message)
            } catch (e: CodexApiException) {
                _signIn.value = SignInUiState(error = e.message ?: "Sign-in failed. Please try again.")
            } catch (e: IOException) {
                _signIn.value = SignInUiState(error = e.message ?: "Network error during sign-in. Please try again.")
            } catch (e: Exception) {
                _signIn.value = SignInUiState(error = e.message ?: "Sign-in failed. Please try again.")
            }
        }
    }

    fun retrySignIn() = beginSignIn()

    fun cancelSignIn() {
        signInJob?.cancel()
        signInJob = null
        _signIn.value = SignInUiState()
        _screen.value = Screen.HOME
    }

    private fun onSignedIn() {
        _signIn.value = SignInUiState()
        _screen.value = Screen.HOME
        graph.usageRepository.clearError()
        UsageWidgetProvider.updateAll(getApplication<Application>())
        graph.syncScheduler.ensurePeriodicSync()
        graph.syncScheduler.enqueueImmediateSync()
        refresh()
    }

    fun signOut() {
        signInJob?.cancel()
        signInJob = null
        graph.authRepository.signOut()
        graph.syncScheduler.cancelAll()
        graph.usageRepository.clearAll()
        _signIn.value = SignInUiState()
        _screen.value = Screen.HOME
        _message.value = "Signed out"
    }

    fun updateSettings(settings: AppSettings) {
        graph.settingsStore.update(settings)
        graph.usageRepository.rescheduleAlarms()
        UsageWidgetProvider.updateAll(getApplication<Application>())
    }

    fun sendTestNotification() {
        val posted = graph.notifier.notifyTest()
        _message.value = if (posted) {
            "Test notification sent"
        } else {
            "Notifications are turned off. Allow them for Usage Reminder in system settings."
        }
    }

    fun onPermissionsMaybeChanged() {
        graph.usageRepository.rescheduleAlarms()
    }

    private companion object {
        const val MAX_POLLS = 120
        const val DEFAULT_CODE_LIFETIME_SECONDS = 900L
    }
}
