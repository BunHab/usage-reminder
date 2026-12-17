package com.vizzy.usagereminder.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vizzy.usagereminder.data.WindowKind
import com.vizzy.usagereminder.data.WindowState
import com.vizzy.usagereminder.ui.theme.AppColors
import com.vizzy.usagereminder.ui.theme.windowAccentColors
import com.vizzy.usagereminder.util.Formatters
import kotlinx.coroutines.delay

private const val KEY_NOTIFICATION_ASKED = "notification_permission_asked"

@Composable
fun HomeScreen(
    state: AppUiState,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onPermissionsMaybeChanged: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var permissionTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permissionTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val notificationsGranted = remember(permissionTick) { areNotificationsEnabled(context) }
    val exactAlarmsGranted = remember(permissionTick) { canScheduleExactAlarms(context) }
    LaunchedEffect(permissionTick) {
        if (permissionTick > 0) onPermissionsMaybeChanged()
    }

    val permissionPrefs = remember { context.getSharedPreferences("ui_state", Context.MODE_PRIVATE) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { permissionTick++ }

    val onEnableNotifications: () -> Unit = {
        val needsRuntimePermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needsRuntimePermission && !permissionPrefs.getBoolean(KEY_NOTIFICATION_ASKED, false)) {
            permissionPrefs.edit().putBoolean(KEY_NOTIFICATION_ASKED, true).apply()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openNotificationSettings(context)
        }
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val snapshot = state.snapshot
    val planLabel = Formatters.formatPlan(snapshot.planType ?: state.credential?.planType)
    val email = snapshot.email ?: state.credential?.email

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "USAGE REMINDER",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppColors.TextTertiary,
                    letterSpacing = 1.6.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Codex limits",
                    style = MaterialTheme.typography.headlineMedium,
                    color = AppColors.TextPrimary,
                )
            }
            CircleIconButton(
                icon = Icons.Rounded.Settings,
                contentDescription = "Settings",
                onClick = onOpenSettings,
            )
        }

        if (planLabel != null || email != null) {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (planLabel != null) {
                    PillBadge(
                        text = planLabel,
                        tint = AppColors.Violet,
                        icon = Icons.Rounded.AutoAwesome,
                    )
                    Spacer(Modifier.width(10.dp))
                }
                if (email != null) {
                    Text(
                        text = email,
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        val error = snapshot.lastError
        if (error != null) {
            Spacer(Modifier.height(16.dp))
            BannerCard(
                icon = Icons.Rounded.ErrorOutline,
                tint = AppColors.Danger,
                title = "Couldn't refresh usage",
                message = error,
                actionLabel = "Retry",
                onAction = onRefresh,
            )
        }

        if (!notificationsGranted) {
            Spacer(Modifier.height(16.dp))
            BannerCard(
                icon = Icons.Rounded.NotificationsOff,
                tint = AppColors.Warning,
                title = "Notifications are off",
                message = "Turn them on to get alerts the moment your limits reset.",
                actionLabel = "Enable",
                onAction = onEnableNotifications,
            )
        }

        if (!exactAlarmsGranted) {
            Spacer(Modifier.height(16.dp))
            BannerCard(
                icon = Icons.Rounded.Alarm,
                tint = AppColors.Warning,
                title = "Exact alarms are off",
                message = "Reset reminders still arrive, but Android may delay them by a few minutes.",
                actionLabel = "Allow",
                onAction = { openExactAlarmSettings(context) },
            )
        }

        Spacer(Modifier.height(20.dp))
        WindowCard(
            kind = WindowKind.FIVE_HOUR,
            window = snapshot.windows[WindowKind.FIVE_HOUR],
            reminderEnabled = state.settings.notifyFiveHour,
            onlyWhenLimitHit = state.settings.onlyWhenLimitHit,
            inverseMode = state.settings.inverseUsage,
            nowMs = nowMs,
        )
        Spacer(Modifier.height(14.dp))
        WindowCard(
            kind = WindowKind.WEEKLY,
            window = snapshot.windows[WindowKind.WEEKLY],
            reminderEnabled = state.settings.notifyWeekly,
            onlyWhenLimitHit = state.settings.onlyWhenLimitHit,
            inverseMode = state.settings.inverseUsage,
            nowMs = nowMs,
        )

        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val updatedAt = snapshot.lastUpdatedAtMs
                Text(
                    text = if (updatedAt != null) "Updated ${Formatters.formatRelativeTime(updatedAt, nowMs)}" else "Not synced yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.TextSecondary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Auto-refreshes every 15 minutes",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.TextTertiary,
                )
            }
            val credits = snapshot.resetCredits
            if (credits != null && credits > 0) {
                PillBadge(
                    text = "$credits reset credit${if (credits == 1) "" else "s"}",
                    tint = AppColors.Success,
                    icon = Icons.Rounded.Bolt,
                )
                Spacer(Modifier.width(10.dp))
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(AppColors.Card)
                    .border(1.dp, AppColors.Border, CircleShape)
                    .clickable(enabled = !state.refreshing, onClick = onRefresh),
                contentAlignment = Alignment.Center,
            ) {
                if (state.refreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = AppColors.Cyan,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh usage",
                        tint = AppColors.TextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        AppCard(
            containerColor = AppColors.BackgroundElevated,
            contentPadding = PaddingValues(16.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = AppColors.TextTertiary,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Reminders fire at the exact reset time. Keep notifications on so Usage Reminder can alert you even when the app is closed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.TextTertiary,
                )
            }
        }
        Spacer(Modifier.height(26.dp))
    }
}

private data class WindowStatus(val label: String, val color: Color)

private fun windowStatus(usedPercent: Int?): WindowStatus = when {
    usedPercent == null -> WindowStatus("No data", AppColors.TextSecondary)
    usedPercent >= 100 -> WindowStatus("Limit reached", AppColors.Danger)
    usedPercent >= 80 -> WindowStatus("Near limit", AppColors.Warning)
    else -> WindowStatus("Available", AppColors.Success)
}

@Composable
private fun WindowCard(
    kind: WindowKind,
    window: WindowState?,
    reminderEnabled: Boolean,
    onlyWhenLimitHit: Boolean,
    inverseMode: Boolean,
    nowMs: Long,
) {
    val accent = windowAccentColors(kind)
    val primaryAccent = accent.first()
    val used = window?.usedPercent
    val shownPercent = used?.let { if (inverseMode) 100 - it else it }
    val gaugeLabel = if (inverseMode) "free" else "used"
    val resetAt = window?.resetAtMs
    val status = windowStatus(used)
    val resetInText = when {
        resetAt == null -> "No active window"
        resetAt > nowMs -> Formatters.formatCountdown(resetAt - nowMs)
        else -> "Any moment now"
    }

    AppCard(contentPadding = PaddingValues(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(
                icon = if (kind == WindowKind.FIVE_HOUR) Icons.Rounded.Schedule else Icons.Rounded.CalendarMonth,
                tint = primaryAccent,
                size = 40.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = kind.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = AppColors.TextPrimary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (kind == WindowKind.FIVE_HOUR) "Rolling 5-hour window" else "Rolling weekly window",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.TextSecondary,
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusChip(text = status.label, color = status.color)
        }

        Spacer(Modifier.height(22.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            RingGauge(
                progress = (shownPercent ?: 0) / 100f,
                colors = accent,
                diameter = 124.dp,
                strokeWidth = 11.dp,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = shownPercent?.toString() ?: "—",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = AppColors.TextPrimary,
                        )
                        Text(
                            text = "%",
                            style = MaterialTheme.typography.titleSmall,
                            color = AppColors.TextSecondary,
                            modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
                        )
                    }
                    Text(
                        text = gaugeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = AppColors.TextTertiary,
                    )
                }
            }

            Spacer(Modifier.width(20.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    text = "RESETS IN",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppColors.TextTertiary,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = resetInText,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, fontWeight = FontWeight.Bold),
                    color = AppColors.TextPrimary,
                )
                if (resetAt != null && resetAt > nowMs) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = Formatters.formatAbsoluteTime(resetAt, nowMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = AppColors.TextSecondary,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (reminderEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                        contentDescription = null,
                        tint = if (reminderEnabled) primaryAccent else AppColors.TextTertiary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            !reminderEnabled -> "Reminder off"
                            onlyWhenLimitHit -> "Alerts only if limit was hit"
                            else -> "Reminder on"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (reminderEnabled) primaryAccent else AppColors.TextTertiary,
                    )
                }
            }
        }
    }
}
