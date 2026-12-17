package com.vizzy.usagereminder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vizzy.usagereminder.ui.theme.AppColors

@Composable
fun WelcomeScreen(
    error: String?,
    onSignIn: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(AppColors.Cyan.copy(alpha = 0.24f), AppColors.Violet.copy(alpha = 0.24f)),
                        ),
                    )
                    .border(1.dp, AppColors.Cyan.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    tint = AppColors.Cyan,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = "USAGE REMINDER",
                style = MaterialTheme.typography.labelSmall,
                color = AppColors.TextSecondary,
                letterSpacing = 1.8.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Spacer(Modifier.height(44.dp))
        Text(
            text = "Never miss a\nCodex reset.",
            style = MaterialTheme.typography.headlineLarge.copy(fontSize = 38.sp, lineHeight = 44.sp),
            color = AppColors.TextPrimary,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Usage Reminder watches your ChatGPT Codex 5-hour and weekly limits and pings you the moment they reset.",
            style = MaterialTheme.typography.bodyLarge,
            color = AppColors.TextSecondary,
        )

        Spacer(Modifier.height(30.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FeatureRow(
                icon = Icons.Rounded.Schedule,
                tint = AppColors.Cyan,
                title = "5-hour & weekly windows",
                subtitle = "See exactly how much of each limit is left.",
            )
            FeatureRow(
                icon = Icons.Rounded.NotificationsActive,
                tint = AppColors.Violet,
                title = "Instant reset alerts",
                subtitle = "Get notified the moment a limit is available again.",
            )
            FeatureRow(
                icon = Icons.Rounded.VerifiedUser,
                tint = AppColors.Success,
                title = "Private by design",
                subtitle = "Sign in with OpenAI's device flow. Tokens stay encrypted on this device.",
            )
        }

        if (error != null) {
            Spacer(Modifier.height(24.dp))
            BannerCard(
                icon = Icons.Rounded.ErrorOutline,
                tint = AppColors.Warning,
                title = "Sign in required",
                message = error,
            )
        }

        Spacer(Modifier.height(36.dp))
        GradientButton(
            text = "Sign in with ChatGPT",
            onClick = onSignIn,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(14.dp))
        CenteredNote(
            text = "You'll get a short code to enter at auth.openai.com. Your password is never shared with this app.",
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
        )
        Spacer(Modifier.height(28.dp))
    }
}
