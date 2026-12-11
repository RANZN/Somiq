package com.ranjan.somiq.auth.ui.phone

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
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ranjan.somiq.auth.ui.components.LoginHeader
import com.ranjan.somiq.auth.ui.phone.PhoneEntryContract.Intent
import com.ranjan.somiq.auth.ui.phone.PhoneEntryContract.UiState
import com.ranjan.somiq.core.presentation.component.CustomTextField
import com.ranjan.somiq.core.presentation.component.OnboardingButton
import com.ranjan.somiq.core.presentation.util.defaultPadding
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.action_continue
import com.ranjan.somiq.core.resources.phone_entry_subtitle
import com.ranjan.somiq.core.resources.phone_entry_title
import com.ranjan.somiq.core.resources.phone_number_placeholder
import org.jetbrains.compose.resources.stringResource

@Composable
fun PhoneEntryScreen(
    uiState: UiState,
    modifier: Modifier = Modifier,
    intent: (Intent) -> Unit,
) {
    val scroll = rememberScrollState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val submitPhone = {
        if (!uiState.isLoading) {
            keyboardController?.hide()
            intent(Intent.Continue)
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
            text = stringResource(Res.string.phone_entry_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = stringResource(Res.string.phone_entry_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val isError = uiState.error != null
        CustomTextField(
            value = uiState.phone,
            onValueChange = { intent(Intent.OnPhoneChange(it)) },
            placeholder = stringResource(Res.string.phone_number_placeholder),
            leadingImageVector = Icons.Outlined.Phone,
            isError = isError,
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
                keyboardType = KeyboardType.Phone,
            ),
            keyboardActions = KeyboardActions(
                onDone = { submitPhone() },
            ),
            modifier = Modifier.semantics { contentType = ContentType.PhoneNumber },
        )
        OnboardingButton(
            text = stringResource(Res.string.action_continue),
            isLoading = uiState.isLoading,
            onClick = { submitPhone() },
        )
    }
}
