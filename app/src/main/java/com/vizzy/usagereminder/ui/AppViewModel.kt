package com.vizzy.usagereminder.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vizzy.usagereminder.AppGraph
import com.vizzy.usagereminder.BuildConfig
import com.vizzy.usagereminder.data.AppSettings
import com.vizzy.usagereminder.data.StoredCredential
import com.vizzy.usagereminder.data.UsageSnapshot
import com.vizzy.usagereminder.network.CodexApiException
import com.vizzy.usagereminder.network.DeviceCode
import com.vizzy.usagereminder.network.DevicePollResult
import com.vizzy.usagereminder.repository.SessionExpiredException
import com.vizzy.usagereminder.repository.SyncOutcome
import com.vizzy.usagereminder.repository.UsageRepository
import com.vizzy.usagereminder.update.ApkInstaller
import com.vizzy.usagereminder.update.InstallResult
import com.vizzy.usagereminder.update.UpdateException
import com.vizzy.usagereminder.update.UpdateInfo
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
    val update: UpdateUiState = UpdateUiState.Idle,
)

/** Manual-only GitHub update flow shown in Settings. */
sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val latestVersionName: String?) : UpdateUiState
    data class Available(val info: UpdateInfo) : UpdateUiState
    data class Downloading(val info: UpdateInfo, val progress: Float?) : UpdateUiState
    data class ReadyToInstall(val info: UpdateInfo) : UpdateUiState
    data class Failed(val message: String, val retryDownload: Boolean = false) : UpdateUiState
}

private data class TransientUiState(
    val refreshing: Boolean,
    val signIn: SignInUiState,
    val message: String?,
    val update: UpdateUiState,
)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val graph = AppGraph

    private val _screen = MutableStateFlow(Screen.HOME)
    private val _refreshing = MutableStateFlow(false)
    private val _signIn = MutableStateFlow(SignInUiState())
    private val _message = MutableStateFlow<String?>(null)
    private val _updateState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)

    private var signInJob: Job? = null
    private var updateJob: Job? = null
    private var pendingUpdate: UpdateInfo? = null

    val uiState: StateFlow<AppUiState> = combine(
        _screen,
        graph.authRepository.credential,
        graph.usageRepository.snapshot,
        graph.settingsStore.settings,
        combine(_refreshing, _signIn, _message, _updateState) { refreshing, signIn, message, update ->
            TransientUiState(refreshing, signIn, message, update)
        },
    ) { screen, credential, snapshot, settings, transient ->
        AppUiState(
            screen = screen,
            credential = credential,
            snapshot = snapshot,
            settings = settings,
            refreshing = transient.refreshing,
            signIn = transient.signIn,
            message = transient.message,
            update = transient.update,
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
                // The user is looking at the app, so refresh silently and mark any detected
                // resets handled without posting a notification over the open screen.
                val outcome = graph.usageRepository.sync(notifyResets = false)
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

    // ---- Manual updates (GitHub Releases) ----------------------------------------------------

    /** Checks GitHub for a newer published build. Only runs when the user taps the button. */
    fun checkForUpdates() {
        val current = _updateState.value
        if (current is UpdateUiState.Checking || current is UpdateUiState.Downloading) return
        updateJob?.cancel()
        pendingUpdate = null
        _updateState.value = UpdateUiState.Checking
        updateJob = viewModelScope.launch {
            try {
                val latest = graph.updateRepository.fetchLatestRelease()
                _updateState.value = when {
                    latest == null -> UpdateUiState.Failed(
                        "No published builds were found on GitHub yet. Try again after the next build finishes.",
                    )
                    latest.isNewerThan(BuildConfig.VERSION_CODE.toLong()) -> {
                        pendingUpdate = latest
                        UpdateUiState.Available(latest)
                    }
                    else -> UpdateUiState.UpToDate(latest.versionName)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: UpdateException) {
                _updateState.value = UpdateUiState.Failed(e.message ?: "Couldn't check for updates.")
            } catch (e: IOException) {
                _updateState.value = UpdateUiState.Failed(
                    "Couldn't reach GitHub. Check your connection and try again.",
                )
            } catch (e: Exception) {
                _updateState.value = UpdateUiState.Failed(e.message ?: "Couldn't check for updates.")
            }
        }
    }

    /** Downloads the available update APK and verifies it before offering installation. */
    fun downloadUpdate() {
        val info = pendingUpdate ?: return
        if (_updateState.value is UpdateUiState.Downloading) return
        _updateState.value = UpdateUiState.Downloading(info, null)
        updateJob = viewModelScope.launch {
            try {
                val file = graph.updateRepository.downloadUpdate(info) { progress ->
                    _updateState.value = UpdateUiState.Downloading(info, progress)
                }
                graph.updateRepository.verifyDownloadedUpdate(file, info)
                _updateState.value = UpdateUiState.ReadyToInstall(info)
            } catch (e: CancellationException) {
                throw e
            } catch (e: UpdateException) {
                _updateState.value = UpdateUiState.Failed(
                    message = e.message ?: "Download failed.",
                    retryDownload = e.retryDownload,
                )
            } catch (e: IOException) {
                _updateState.value = UpdateUiState.Failed(
                    message = "Download failed. Check your connection and try again.",
                    retryDownload = true,
                )
            } catch (e: Exception) {
                _updateState.value = UpdateUiState.Failed(
                    message = e.message ?: "Download failed.",
                    retryDownload = true,
                )
            }
        }
    }

    /** Opens Android's installer, or the "install unknown apps" screen the first time. */
    fun installUpdate() {
        val app = getApplication<Application>()
        val file = graph.updateRepository.downloadedApkFile()
        when (ApkInstaller.install(app, file)) {
            InstallResult.Started -> Unit
            InstallResult.NeedsPermission -> {
                ApkInstaller.openInstallPermissionSettings(app)
                _message.value = "Allow installs for Usage Reminder, then tap Install update again."
            }
            InstallResult.Failed -> {
                _updateState.value = UpdateUiState.Failed(
                    message = "The update file is missing. Download it again.",
                    retryDownload = true,
                )
            }
        }
    }

    private companion object {
        const val MAX_POLLS = 120
        const val DEFAULT_CODE_LIFETIME_SECONDS = 900L
    }
}
