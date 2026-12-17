package com.vizzy.usagereminder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vizzy.usagereminder.ui.theme.AppColors

@Composable
fun SignInScreen(
    state: SignInUiState,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onOpenAuthPage: () -> Unit,
    onCopyCode: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
            .systemBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircleIconButton(
                icon = Icons.Rounded.Close,
                contentDescription = "Cancel sign-in",
                onClick = onCancel,
            )
            Spacer(Modifier.width(14.dp))
            Text("Sign in with ChatGPT", style = MaterialTheme.typography.titleLarge, color = AppColors.TextPrimary)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(top = 28.dp, bottom = 24.dp),
        ) {
            when {
                state.error != null -> ErrorContent(
                    message = state.error,
                    onRetry = onRetry,
                    onCancel = onCancel,
                )

                state.deviceCode != null -> DeviceCodeContent(
                    code = state.deviceCode,
                    onCopyCode = onCopyCode,
                    onOpenAuthPage = onOpenAuthPage,
                    onCancel = onCancel,
                )

                else -> LoadingContent()
            }
        }
    }
}

@Composable
private fun LoadingContent() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = AppColors.Cyan, strokeWidth = 3.dp)
        Spacer(Modifier.height(20.dp))
        Text(
            text = "Requesting a sign-in code…",
            style = MaterialTheme.typography.bodyMedium,
            color = AppColors.TextSecondary,
        )
    }
}

@Composable
private fun ErrorContent(
    message: String,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
) {
    BannerCard(
        icon = Icons.Rounded.ErrorOutline,
        tint = AppColors.Danger,
        title = "Sign-in didn't finish",
        message = message,
    )
    Spacer(Modifier.height(24.dp))
    GradientButton(
        text = "Try again",
        onClick = onRetry,
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(12.dp))
    SecondaryButton(
        text = "Back",
        onClick = onCancel,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun DeviceCodeContent(
    code: com.vizzy.usagereminder.network.DeviceCode,
    onCopyCode: (String) -> Unit,
    onOpenAuthPage: () -> Unit,
    onCancel: () -> Unit,
) {
    SectionLabel("Step 1 · Copy this code")
    Spacer(Modifier.height(12.dp))
    AppCard(
        containerColor = AppColors.CardElevated,
        borderColor = AppColors.BorderStrong,
        contentPadding = PaddingValues(20.dp),
    ) {
        Text(
            text = formatUserCode(code.userCode),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 31.sp,
                letterSpacing = 3.sp,
            ),
            color = AppColors.TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(18.dp))
        SecondaryButton(
            text = "Copy code",
            onClick = { onCopyCode(code.userCode) },
            modifier = Modifier.fillMaxWidth(),
            leadingIcon = Icons.Rounded.ContentCopy,
        )
    }

    Spacer(Modifier.height(26.dp))
    SectionLabel("Step 2 · Enter it on OpenAI's page")
    Spacer(Modifier.height(12.dp))
    Text(
        text = "Open the sign-in page, enter the code above, and approve access for Codex.",
        style = MaterialTheme.typography.bodyMedium,
        color = AppColors.TextSecondary,
    )
    Spacer(Modifier.height(14.dp))
    GradientButton(
        text = "Open auth.openai.com",
        onClick = onOpenAuthPage,
        modifier = Modifier.fillMaxWidth(),
        leadingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
    )

    Spacer(Modifier.height(26.dp))
    val waitingShape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(waitingShape)
            .background(AppColors.Card)
            .border(1.dp, AppColors.Border, waitingShape)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            color = AppColors.Cyan,
            strokeWidth = 2.dp,
        )
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                text = "Waiting for authorization…",
                style = MaterialTheme.typography.titleSmall,
                color = AppColors.TextPrimary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "This screen updates automatically once you approve.",
                style = MaterialTheme.typography.bodySmall,
                color = AppColors.TextSecondary,
            )
        }
    }

    Spacer(Modifier.height(18.dp))
    SecondaryButton(
        text = "Cancel",
        onClick = onCancel,
        modifier = Modifier.fillMaxWidth(),
        contentColor = AppColors.TextSecondary,
    )
}

internal fun formatUserCode(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.length == 8 && trimmed.none { it == '-' }) {
        return "${trimmed.substring(0, 4)}-${trimmed.substring(4)}"
    }
    return trimmed
}
