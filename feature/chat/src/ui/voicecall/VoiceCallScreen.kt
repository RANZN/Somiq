package com.ranjan.somiq.chat.ui.voicecall

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ranjan.somiq.chat.ui.voicecall.VoiceCallContract.Intent
import com.ranjan.somiq.chat.ui.voicecall.VoiceCallContract.UiState
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.chat_call_in_progress
import com.ranjan.somiq.core.resources.chat_end_call
import com.ranjan.somiq.core.resources.chat_start_call
import com.ranjan.somiq.core.resources.chat_voice_call
import org.jetbrains.compose.resources.stringResource

@Composable
fun VoiceCallScreen(
    uiState: UiState,
    onIntent: (Intent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.height(80.dp))
        Spacer(Modifier.height(16.dp))
        Text(uiState.otherUserName, style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(Res.string.chat_voice_call), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(32.dp))
        when {
            uiState.isConnecting -> CircularProgressIndicator()
            uiState.isActive -> Text(
                stringResource(Res.string.chat_call_in_progress),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Spacer(Modifier.height(48.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!uiState.isActive && !uiState.isConnecting) {
                IconButton(onClick = { onIntent(Intent.StartCall) }) {
                    Icon(
                        Icons.Default.Call,
                        contentDescription = stringResource(Res.string.chat_start_call),
                    )
                }
            }
            IconButton(onClick = { onIntent(Intent.EndCall) }) {
                Icon(
                    Icons.Default.CallEnd,
                    contentDescription = stringResource(Res.string.chat_end_call),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
