package com.ranjan.somiq.chat.ui.videocall

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ranjan.somiq.chat.ui.videocall.VideoCallContract.Intent
import com.ranjan.somiq.chat.ui.videocall.VideoCallContract.UiState
import com.ranjan.somiq.core.resources.Res
import com.ranjan.somiq.core.resources.chat_end_call
import com.ranjan.somiq.core.resources.chat_start_call
import com.ranjan.somiq.core.resources.chat_turn_off_camera
import com.ranjan.somiq.core.resources.chat_turn_on_camera
import com.ranjan.somiq.core.resources.chat_video_call
import com.ranjan.somiq.core.resources.chat_video_call_in_progress
import org.jetbrains.compose.resources.stringResource

@Composable
fun VideoCallScreen(
    uiState: UiState,
    modifier: Modifier = Modifier,
    onIntent: (Intent) -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.height(80.dp))
                Text(uiState.otherUserName, style = MaterialTheme.typography.headlineMedium)
                Text(stringResource(Res.string.chat_video_call), style = MaterialTheme.typography.bodyMedium)
                when {
                    uiState.isConnecting -> CircularProgressIndicator(Modifier.padding(16.dp))
                    uiState.isActive -> Text(
                        stringResource(Res.string.chat_video_call_in_progress),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            Row(
                modifier = Modifier.padding(bottom = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (uiState.isActive) {
                    IconButton(onClick = { onIntent(Intent.ToggleCamera) }) {
                        Icon(
                            if (uiState.isCameraOn) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            contentDescription = stringResource(
                                if (uiState.isCameraOn) Res.string.chat_turn_off_camera else Res.string.chat_turn_on_camera
                            ),
                        )
                    }
                }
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
}
