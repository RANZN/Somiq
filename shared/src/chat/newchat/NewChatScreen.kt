package com.ranjan.somiq.chat.newchat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ranjan.somiq.chat.domain.model.ChatParticipant
import com.ranjan.somiq.chat.ui.newchat.NewChatContract.Intent
import com.ranjan.somiq.chat.ui.newchat.NewChatContract.UiState
import com.ranjan.somiq.chat.components.ChatAvatar
import com.ranjan.somiq.core.presentation.error.asString
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.action_back
import com.ranjan.somiq.core.resources.chat_create_group
import com.ranjan.somiq.core.resources.chat_group_name_placeholder
import com.ranjan.somiq.core.resources.chat_new_chat_title
import com.ranjan.somiq.core.resources.chat_new_group_title
import com.ranjan.somiq.core.resources.chat_no_users_found
import com.ranjan.somiq.core.resources.chat_search_users_placeholder
import com.ranjan.somiq.core.resources.chat_search_users_prompt
import com.ranjan.somiq.core.resources.chat_tap_to_retry
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewChatScreen(
    uiState: UiState,
    onIntent: (Intent) -> Unit,
    listOverlay: (@Composable BoxScope.(LazyListState) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { onIntent(Intent.NavigateBack) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(Res.string.action_back),
                        )
                    }
                },
                title = {
                    Text(
                        text = if (uiState.isGroupMode) {
                            stringResource(Res.string.chat_new_group_title)
                        } else {
                            stringResource(Res.string.chat_new_chat_title)
                        },
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                actions = {
                    if (uiState.isGroupMode) {
                        Button(
                            onClick = { onIntent(Intent.CreateGroup) },
                            enabled = uiState.canCreateGroup,
                            modifier = Modifier.padding(end = 8.dp),
                        ) {
                            Text(stringResource(Res.string.chat_create_group))
                        }
                    } else {
                        TextButton(onClick = { onIntent(Intent.ToggleGroupMode) }) {
                            Icon(
                                imageVector = Icons.Default.GroupAdd,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp).padding(end = 4.dp),
                            )
                            Text(stringResource(Res.string.chat_new_group_title))
                        }
                    }
                },
            )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp),
            ) {
                if (uiState.isCreating) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                if (uiState.isGroupMode) {
                    OutlinedTextField(
                        value = uiState.groupTitle,
                        onValueChange = { onIntent(Intent.OnGroupTitleChange(it)) },
                        placeholder = { Text(stringResource(Res.string.chat_group_name_placeholder)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                    )

                    if (uiState.selectedUsers.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            uiState.selectedUsers.forEach { user ->
                                InputChip(
                                    selected = true,
                                    onClick = { onIntent(Intent.OnRemoveSelectedUser(user.id)) },
                                    label = { Text(user.name) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = uiState.query,
                    onValueChange = { onIntent(Intent.OnQueryChange(it)) },
                    placeholder = { Text(stringResource(Res.string.chat_search_users_placeholder)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("new_chat_search_input"),
                )

                when {
                    uiState.isSearching -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    uiState.error != null -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .padding(24.dp)
                                    .clickable { onIntent(Intent.RetrySearch) },
                            ) {
                                Text(
                                    text = uiState.error?.asString().orEmpty(),
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = stringResource(Res.string.chat_tap_to_retry),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    uiState.query.isBlank() && uiState.displayedUsers.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(Res.string.chat_search_users_prompt),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    uiState.displayedUsers.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(Res.string.chat_no_users_found),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    else -> {
                        val selectedIds = uiState.selectedUsers.mapTo(HashSet()) { it.id }
                        val listState = rememberLazyListState()
                        Box(modifier = Modifier.fillMaxSize()) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize().testTag("new_chat_user_list"),
                                contentPadding = PaddingValues(vertical = 8.dp),
                            ) {
                                items(
                                    items = uiState.displayedUsers,
                                    key = { it.id },
                                ) { user ->
                                    val isSelected = user.id in selectedIds
                                    UserPickerRow(
                                        user = user,
                                        showCheckbox = uiState.isGroupMode,
                                        isSelected = isSelected,
                                        onClick = { onIntent(Intent.OnUserClick(user)) },
                                    )
                                }
                            }
                            listOverlay?.invoke(this, listState)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserPickerRow(
    user: ChatParticipant,
    showCheckbox: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ChatAvatar(
            imageUrl = user.profilePictureUrl,
            displayName = user.name,
            size = 44.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = user.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!user.username.isNullOrBlank()) {
                Text(
                    text = "@${user.username}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (showCheckbox) {
            Icon(
                imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Outlined.Circle,
                contentDescription = null,
                tint = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Preview
@Composable
private fun NewChatScreenPreview() {
    NewChatScreen(
        uiState = UiState(
            query = "alex",
            users = listOf(
                ChatParticipant(id = "u2", name = "Alex Rivera", username = "alex"),
                ChatParticipant(id = "u3", name = "Alexa Chen", username = "alexac"),
            ),
        ),
        onIntent = {},
    )
}
