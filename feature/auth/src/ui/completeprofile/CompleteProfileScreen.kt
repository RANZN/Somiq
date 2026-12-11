package com.ranjan.somiq.auth.ui.completeprofile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ranjan.somiq.auth.ui.completeprofile.CompleteProfileContract.Intent
import com.ranjan.somiq.auth.ui.completeprofile.CompleteProfileContract.UiState
import com.ranjan.somiq.auth.ui.components.CompleteProfileHeader
import com.ranjan.somiq.auth.ui.components.OptionalProfileAvatar
import com.ranjan.somiq.core.presentation.component.CustomTextField
import com.ranjan.somiq.core.presentation.model.asString
import com.ranjan.somiq.core.presentation.component.OnboardingButton
import com.ranjan.somiq.core.presentation.util.defaultPadding
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.action_save_and_continue
import com.ranjan.somiq.core.resources.checking_username
import com.ranjan.somiq.core.resources.complete_profile_title
import com.ranjan.somiq.core.resources.email_optional_placeholder
import com.ranjan.somiq.core.resources.name_placeholder
import com.ranjan.somiq.core.resources.username_placeholder
import org.jetbrains.compose.resources.stringResource

@Composable
fun CompleteProfileScreen(
    uiState: UiState,
    modifier: Modifier = Modifier,
    intent: (Intent) -> Unit,
) {
    val scrollState = rememberScrollState()
    val keyboardController = LocalSoftwareKeyboardController.current
    val (nameFocus, usernameFocus, emailFocus, submitFocus) = remember { FocusRequester.createRefs() }
    val submitProfile = {
        if (!uiState.isLoading) {
            keyboardController?.hide()
            intent(Intent.Submit)
        }
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .defaultPadding()
            .verticalScroll(scrollState)
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        CompleteProfileHeader(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
        )
        Text(
            text = stringResource(Res.string.complete_profile_title),
            style = MaterialTheme.typography.headlineSmall,
        )

        val nameError by remember(uiState.error) {
            derivedStateOf { uiState.error.find { it is UiState.Error.Name } }
        }
        CustomTextField(
            value = uiState.name,
            onValueChange = { intent(Intent.OnNameChange(it)) },
            placeholder = stringResource(Res.string.name_placeholder),
            leadingImageVector = Icons.Outlined.Person,
            isError = nameError != null,
            errorMessage = nameError?.getMessage()?.asString(),
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = true,
                imeAction = ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(
                onNext = { usernameFocus.requestFocus() },
            ),
            textFieldModifier = Modifier
                .focusRequester(nameFocus)
                .focusProperties { next = usernameFocus },
            modifier = Modifier.semantics { contentType = ContentType.PersonFullName },
        )

        OptionalProfileAvatar(
            name = uiState.name,
            profilePictureUrl = uiState.selectedLocalImageUri ?: uiState.profilePictureUrl,
            onClick = { intent(Intent.AddPhotoClick) },
            modifier = Modifier.fillMaxWidth(),
        )

        val userIdError by remember(uiState.error) {
            derivedStateOf { uiState.error.find { it is UiState.Error.UserId } }
        }
        val isUserIdAvailable = uiState.userIdAvailable == true && userIdError == null
        CustomTextField(
            value = uiState.userId,
            onValueChange = { intent(Intent.OnUserIdChange(it)) },
            onFocusChanged = { intent(Intent.OnUserIdFocusChanged(it.isFocused)) },
            placeholder = stringResource(Res.string.username_placeholder),
            leadingImageVector = Icons.Outlined.Person,
            isError = userIdError != null,
            isSuccess = isUserIdAvailable,
            errorMessage = userIdError?.getMessage()?.asString(),
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                imeAction = ImeAction.Next,
                keyboardType = KeyboardType.Text,
            ),
            keyboardActions = KeyboardActions(
                onNext = { emailFocus.requestFocus() },
            ),
            textFieldModifier = Modifier
                .focusRequester(usernameFocus)
                .focusProperties {
                    previous = nameFocus
                    next = emailFocus
                },
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentType = ContentType.NewUsername },
        )
        if (uiState.isCheckingUserId) {
            Text(
                text = stringResource(Res.string.checking_username),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        val emailError by remember(uiState.error) {
            derivedStateOf { uiState.error.find { it is UiState.Error.Email } }
        }
        CustomTextField(
            value = uiState.email,
            onValueChange = { intent(Intent.OnEmailChange(it)) },
            placeholder = stringResource(Res.string.email_optional_placeholder),
            leadingImageVector = Icons.Outlined.Email,
            isError = emailError != null,
            errorMessage = emailError?.getMessage()?.asString(),
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
                keyboardType = KeyboardType.Email,
            ),
            keyboardActions = KeyboardActions(
                onDone = { submitProfile() },
            ),
            textFieldModifier = Modifier
                .focusRequester(emailFocus)
                .focusProperties {
                    previous = usernameFocus
                    next = submitFocus
                },
            modifier = Modifier.semantics { contentType = ContentType.EmailAddress },
        )

        OnboardingButton(
            text = stringResource(Res.string.action_save_and_continue),
            isLoading = uiState.isLoading,
            modifier = Modifier
                .focusRequester(submitFocus)
                .focusProperties { previous = emailFocus },
            onClick = { submitProfile() },
        )
    }
}

@Preview
@Composable
private fun CompleteProfilePrev() {
    CompleteProfileScreen(UiState(), modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {}
}
