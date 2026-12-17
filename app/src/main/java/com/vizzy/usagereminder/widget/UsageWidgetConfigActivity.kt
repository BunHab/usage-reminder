package com.vizzy.usagereminder.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vizzy.usagereminder.data.SettingsStore
import com.vizzy.usagereminder.data.WindowKind
import com.vizzy.usagereminder.ui.AppCard
import com.vizzy.usagereminder.ui.CircleIconButton
import com.vizzy.usagereminder.ui.GradientButton
import com.vizzy.usagereminder.ui.IconBadge
import com.vizzy.usagereminder.ui.RingGauge
import com.vizzy.usagereminder.ui.SecondaryButton
import com.vizzy.usagereminder.ui.SectionLabel
import com.vizzy.usagereminder.ui.theme.AppColors
import com.vizzy.usagereminder.ui.theme.UsageReminderTheme
import com.vizzy.usagereminder.ui.theme.windowAccentColors

/**
 * Configuration screen for the single widget provider. Each placed widget gets its own
 * [WidgetConfig] (which limit(s) to show and what sits in the compact ring center).
 */
class UsageWidgetConfigActivity : ComponentActivity() {
    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        setResult(RESULT_CANCELED, resultIntent())
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )

        val configStore = WidgetConfigStore(this)
        val initialConfig = configStore.load(appWidgetId)
        val inverseUsage = SettingsStore(this).settings.value.inverseUsage

        setContent {
            UsageReminderTheme {
                WidgetConfigScreen(
                    initialConfig = initialConfig,
                    inverseUsage = inverseUsage,
                    onCancel = { finish() },
                    onSave = { config ->
                        configStore.save(appWidgetId, config)
                        UsageWidgetProvider.updateWidget(applicationContext, appWidgetId)
                        setResult(RESULT_OK, resultIntent())
                        finish()
                    },
                )
            }
        }
    }

    private fun resultIntent(): Intent =
        Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
}

@Composable
private fun WidgetConfigScreen(
    initialConfig: WidgetConfig,
    inverseUsage: Boolean,
    onCancel: () -> Unit,
    onSave: (WidgetConfig) -> Unit,
) {
    var windowName by rememberSaveable { mutableStateOf(initialConfig.window.name) }
    var centerName by rememberSaveable { mutableStateOf(initialConfig.ringCenter.name) }
    val window = WidgetWindow.valueOf(windowName)
    val center = CompactRingCenter.valueOf(centerName)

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
                contentDescription = "Cancel",
                onClick = onCancel,
            )
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    text = "WIDGET",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppColors.TextTertiary,
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Set up widget",
                    style = MaterialTheme.typography.headlineMedium,
                    color = AppColors.TextPrimary,
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            PreviewCard(window = window, center = center, inverseUsage = inverseUsage)

            Spacer(Modifier.height(22.dp))
            SectionLabel("Limits shown")
            Spacer(Modifier.height(10.dp))
            AppCard(contentPadding = PaddingValues(0.dp)) {
                SelectRow(
                    icon = Icons.Rounded.Schedule,
                    tint = AppColors.Cyan,
                    title = "5-hour limit",
                    subtitle = "Usage and reset time for the 5-hour window",
                    selected = window == WidgetWindow.FIVE_HOUR,
                    onClick = { windowName = WidgetWindow.FIVE_HOUR.name },
                )
                HorizontalDivider(color = AppColors.Border, modifier = Modifier.padding(horizontal = 18.dp))
                SelectRow(
                    icon = Icons.Rounded.CalendarMonth,
                    tint = AppColors.Violet,
                    title = "Weekly limit",
                    subtitle = "Usage and reset time for the weekly window",
                    selected = window == WidgetWindow.WEEKLY,
                    onClick = { windowName = WidgetWindow.WEEKLY.name },
                )
                HorizontalDivider(color = AppColors.Border, modifier = Modifier.padding(horizontal = 18.dp))
                SelectRow(
                    icon = Icons.Rounded.Dashboard,
                    tint = AppColors.Sky,
                    title = "Both limits",
                    subtitle = "5-hour and weekly side by side, each with its reset time",
                    selected = window == WidgetWindow.BOTH,
                    onClick = { windowName = WidgetWindow.BOTH.name },
                )
            }

            if (window != WidgetWindow.BOTH) {
                Spacer(Modifier.height(22.dp))
                SectionLabel("Square ring center")
                Spacer(Modifier.height(10.dp))
                AppCard(contentPadding = PaddingValues(0.dp)) {
                    SelectRow(
                        icon = Icons.Rounded.Schedule,
                        tint = AppColors.Cyan,
                        title = "Reset time",
                        subtitle = "Put the reset clock in the middle of the ring",
                        selected = center == CompactRingCenter.RESET_TIME,
                        onClick = { centerName = CompactRingCenter.RESET_TIME.name },
                    )
                    HorizontalDivider(color = AppColors.Border, modifier = Modifier.padding(horizontal = 18.dp))
                    SelectRow(
                        icon = Icons.Rounded.Percent,
                        tint = AppColors.Sky,
                        title = "Usage percentage",
                        subtitle = "Put used or free percent in the ring; reset time moves below",
                        selected = center == CompactRingCenter.PERCENT,
                        onClick = { centerName = CompactRingCenter.PERCENT.name },
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Resize the widget on your home screen to switch between the wide card and the square ring. Ring fill follows Inverse mode in the app: used normally, or free when Inverse mode is on.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.TextTertiary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            } else {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Wide widgets show both limits side by side with their reset times. Resize to a square to stack them in a compact ring view.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.TextTertiary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }

            Spacer(Modifier.height(26.dp))
            GradientButton(
                text = "Save widget",
                onClick = { onSave(WidgetConfig(window = window, ringCenter = center)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            SecondaryButton(
                text = "Cancel",
                onClick = onCancel,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SelectRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon = icon, tint = tint, size = 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = AppColors.TextPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.TextSecondary,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = if (selected) "Selected" else "Not selected",
            tint = if (selected) tint else AppColors.TextTertiary,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun PreviewCard(
    window: WidgetWindow,
    center: CompactRingCenter,
    inverseUsage: Boolean,
) {
    AppCard(containerColor = AppColors.BackgroundElevated, contentPadding = PaddingValues(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(210.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(AppColors.Card)
                    .border(1.dp, AppColors.Border, RoundedCornerShape(22.dp))
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (window == WidgetWindow.BOTH) {
                    BothPreview(inverseUsage = inverseUsage)
                } else {
                    SinglePreview(window = window, center = center, inverseUsage = inverseUsage)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Sample preview. Resize on your home screen to switch between wide and square layouts.",
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.TextTertiary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SinglePreview(
    window: WidgetWindow,
    center: CompactRingCenter,
    inverseUsage: Boolean,
) {
    val kind = if (window == WidgetWindow.WEEKLY) WindowKind.WEEKLY else WindowKind.FIVE_HOUR
    val sampleUsed = if (kind == WindowKind.FIVE_HOUR) 49 else 18
    val sampleShown = if (inverseUsage) 100 - sampleUsed else sampleUsed
    val accent = windowAccentColors(kind)
    val title = if (kind == WindowKind.FIVE_HOUR) "5-HOUR LIMIT" else "WEEKLY LIMIT"

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
            ),
            color = accent.first(),
        )
        Spacer(Modifier.height(4.dp))
        RingGauge(
            progress = sampleShown / 100f,
            colors = accent,
            diameter = 82.dp,
            strokeWidth = 8.dp,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (center == CompactRingCenter.RESET_TIME) {
                    Text(
                        text = "6:02 AM",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.TextPrimary,
                        maxLines = 1,
                    )
                    Text(
                        text = "RESETS",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.TextSecondary,
                    )
                } else {
                    Text(
                        text = "$sampleShown%",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.TextPrimary,
                        maxLines = 1,
                    )
                    Text(
                        text = if (inverseUsage) "free" else "used",
                        fontSize = 9.sp,
                        color = AppColors.TextSecondary,
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (center == CompactRingCenter.RESET_TIME) {
                "$sampleShown% ${if (inverseUsage) "free" else "used"}"
            } else if (kind == WindowKind.FIVE_HOUR) {
                "Resets 6:02 AM"
            } else {
                "Resets Tue 6:02 AM"
            },
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BothPreview(inverseUsage: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BothPreviewRow(
            title = "5-HOUR",
            kind = WindowKind.FIVE_HOUR,
            sampleUsed = 49,
            inverseUsage = inverseUsage,
            resetLine = "Resets today",
        )
        BothPreviewRow(
            title = "WEEKLY",
            kind = WindowKind.WEEKLY,
            sampleUsed = 18,
            inverseUsage = inverseUsage,
            resetLine = "Resets Tue",
        )
    }
}

@Composable
private fun BothPreviewRow(
    title: String,
    kind: WindowKind,
    sampleUsed: Int,
    inverseUsage: Boolean,
    resetLine: String,
) {
    val shown = if (inverseUsage) 100 - sampleUsed else sampleUsed
    val accent = windowAccentColors(kind)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RingGauge(
            progress = shown / 100f,
            colors = accent,
            diameter = 46.dp,
            strokeWidth = 4.5.dp,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "$shown%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.TextPrimary,
                    maxLines = 1,
                )
                Text(
                    text = if (inverseUsage) "free" else "used",
                    fontSize = 7.sp,
                    color = AppColors.TextSecondary,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                ),
                color = accent.first(),
            )
            Text(
                text = "6:02 AM",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = AppColors.TextPrimary,
                maxLines = 1,
            )
            Text(
                text = resetLine,
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.TextSecondary,
                maxLines = 1,
            )
        }
    }
}
