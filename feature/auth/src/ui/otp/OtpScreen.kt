package com.ranjan.somiq.auth.ui.otp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ranjan.somiq.auth.ui.components.LoginHeader
import com.ranjan.somiq.auth.ui.otp.OtpContract.Intent
import com.ranjan.somiq.auth.ui.otp.OtpContract.UiState
import com.ranjan.somiq.core.presentation.component.CustomTextField
import com.ranjan.somiq.core.presentation.component.OnboardingButton
import com.ranjan.somiq.core.presentation.util.defaultPadding
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.action_verify
import com.ranjan.somiq.core.resources.otp_attempt_remaining_single
import com.ranjan.somiq.core.resources.otp_attempts_remaining
import com.ranjan.somiq.core.resources.otp_code_placeholder
import com.ranjan.somiq.core.resources.otp_enter_code_title
import com.ranjan.somiq.core.resources.otp_sent_to
import org.jetbrains.compose.resources.stringResource

@Composable
fun OtpScreen(
    uiState: UiState,
    modifier: Modifier = Modifier,
    intent: (Intent) -> Unit,
) {
    val scroll = rememberScrollState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val submitOtp = {
        if (uiState.isSixDigitOtp && !uiState.isLoading) {
            keyboardController?.hide()
            intent(Intent.Verify)
        }
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .defaultPadding()
            .verticalScroll(scroll)
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        LoginHeader(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp)
        )
        Text(
            text = stringResource(Res.string.otp_enter_code_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = stringResource(Res.string.otp_sent_to, uiState.phoneDisplay),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val remaining =
            OtpContract.MAX_OTP_FAILURES_BEFORE_LOCKOUT - uiState.failedAttempts
        if (uiState.failedAttempts in 1..<OtpContract.MAX_OTP_FAILURES_BEFORE_LOCKOUT) {
            Text(
                text = if (remaining == 1) {
                    stringResource(Res.string.otp_attempt_remaining_single)
                } else {
                    stringResource(Res.string.otp_attempts_remaining, remaining)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        CustomTextField(
            value = uiState.otp,
            onValueChange = { intent(Intent.OnOtpChange(it)) },
            placeholder = stringResource(Res.string.otp_code_placeholder),
            leadingImageVector = Icons.Outlined.Lock,
            isError = uiState.error != null,
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
                keyboardType = KeyboardType.NumberPassword,
            ),
            keyboardActions = KeyboardActions(
                onDone = { submitOtp() },
            ),
            modifier = Modifier.semantics { contentType = ContentType.SmsOtpCode },
        )
        OnboardingButton(
            text = stringResource(Res.string.action_verify),
            isLoading = uiState.isLoading,
            enabled = uiState.isSixDigitOtp,
            onClick = { submitOtp() },
        )
    }
}
