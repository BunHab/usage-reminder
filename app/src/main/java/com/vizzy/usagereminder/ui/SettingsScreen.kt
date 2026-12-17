package com.vizzy.usagereminder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vizzy.usagereminder.data.AppSettings
import com.vizzy.usagereminder.ui.theme.AppColors
import com.vizzy.usagereminder.util.Formatters

@Composable
fun SettingsScreen(
    state: AppUiState,
    onBack: () -> Unit,
    onUpdateSettings: (AppSettings) -> Unit,
    onTestNotification: () -> Unit,
    onSignOut: () -> Unit,
) {
    var showSignOutDialog by remember { mutableStateOf(false) }
    val settings = state.settings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = onBack,
            )
            Spacer(Modifier.width(14.dp))
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = AppColors.TextPrimary,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(10.dp))
            SectionLabel("Reminders")
            Spacer(Modifier.height(10.dp))
            AppCard(contentPadding = PaddingValues(0.dp)) {
                ToggleRow(
                    icon = Icons.Rounded.Schedule,
                    tint = AppColors.Cyan,
                    title = "5-hour limit",
                    subtitle = "Alert when the 5-hour window resets",
                    checked = settings.notifyFiveHour,
                    onCheckedChange = { onUpdateSettings(settings.copy(notifyFiveHour = it)) },
                )
                HorizontalDivider(color = AppColors.Border, modifier = Modifier.padding(horizontal = 18.dp))
                ToggleRow(
                    icon = Icons.Rounded.CalendarMonth,
                    tint = AppColors.Violet,
                    title = "Weekly limit",
                    subtitle = "Alert when the weekly window resets",
                    checked = settings.notifyWeekly,
                    onCheckedChange = { onUpdateSettings(settings.copy(notifyWeekly = it)) },
                )
                HorizontalDivider(color = AppColors.Border, modifier = Modifier.padding(horizontal = 18.dp))
                ToggleRow(
                    icon = Icons.Rounded.Bolt,
                    tint = AppColors.Warning,
                    title = "Only when limit was hit",
                    subtitle = "Skip alerts for windows that reset below 100%",
                    checked = settings.onlyWhenLimitHit,
                    onCheckedChange = { onUpdateSettings(settings.copy(onlyWhenLimitHit = it)) },
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Usage Reminder checks your limits every 15 minutes in the background and sets an alarm for each reset time, so alerts arrive even when the app is closed.",
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.TextTertiary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            Spacer(Modifier.height(24.dp))
            SectionLabel("Display")
            Spacer(Modifier.height(10.dp))
            AppCard(contentPadding = PaddingValues(0.dp)) {
                ToggleRow(
                    icon = Icons.Rounded.SwapHoriz,
                    tint = AppColors.Sky,
                    title = "Inverse mode",
                    subtitle = "Show free usage instead of used",
                    checked = settings.inverseUsage,
                    onCheckedChange = { onUpdateSettings(settings.copy(inverseUsage = it)) },
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Home screen widgets follow Inverse mode too. Add Usage Reminder from your launcher's widget picker, choose 5-hour, weekly, or both, then resize between wide cards and the square ring.",
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.TextTertiary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            Spacer(Modifier.height(24.dp))
            SectionLabel("Notifications")
            Spacer(Modifier.height(10.dp))
            AppCard(contentPadding = PaddingValues(0.dp)) {
                ActionRow(
                    icon = Icons.Rounded.NotificationsActive,
                    tint = AppColors.Success,
                    title = "Send a test notification",
                    subtitle = "Check that alerts reach your phone",
                    onClick = onTestNotification,
                )
            }

            Spacer(Modifier.height(24.dp))
            SectionLabel("Account")
            Spacer(Modifier.height(10.dp))
            AppCard(contentPadding = PaddingValues(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(icon = Icons.Rounded.VerifiedUser, tint = AppColors.Cyan, size = 40.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = state.snapshot.email ?: state.credential?.email ?: "ChatGPT account",
                            style = MaterialTheme.typography.titleSmall,
                            color = AppColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = Formatters.formatPlan(state.snapshot.planType ?: state.credential?.planType)
                                ?: "Connected via Codex OAuth",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppColors.TextSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                SecondaryButton(
                    text = "Sign out",
                    onClick = { showSignOutDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = Icons.AutoMirrored.Rounded.Logout,
                    contentColor = AppColors.Danger,
                    borderColor = AppColors.Danger.copy(alpha = 0.35f),
                )
            }

            Spacer(Modifier.height(28.dp))
            Text(
                text = "Usage Reminder 1.0.0\nCredentials are encrypted and stored only on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.TextTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = AppColors.CardElevated,
            titleContentColor = AppColors.TextPrimary,
            textContentColor = AppColors.TextSecondary,
            title = { Text("Sign out of ChatGPT?") },
            text = {
                Text("Usage Reminder will stop tracking your limits and cancel all scheduled reminders until you sign in again.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                ) {
                    Text("Sign out", color = AppColors.Danger, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Cancel", color = AppColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon = icon, tint = tint, size = 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = AppColors.TextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF07131A),
                checkedTrackColor = tint,
                checkedBorderColor = tint,
                uncheckedThumbColor = AppColors.TextSecondary,
                uncheckedTrackColor = AppColors.Track,
                uncheckedBorderColor = AppColors.BorderStrong,
            ),
        )
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon = icon, tint = tint, size = 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = AppColors.TextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AppColors.TextSecondary)
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = AppColors.TextTertiary,
            modifier = Modifier.width(20.dp),
        )
    }
}
