package com.ranjan.somiq.feed.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ranjan.somiq.core.presentation.component.AppAsyncImage

private val DefaultRingColors = listOf(
    Color(0xFFFF3B5C),
    Color(0xFFF59E0B),
    Color(0xFF8B5CF6),
)

@Composable
fun UserAvatar(
    imageUrl: String?,
    displayName: String,
    size: Dp,
    modifier: Modifier = Modifier,
    showRing: Boolean = false,
) {
    val ringModifier = if (showRing) {
        Modifier
            .size(size)
            .border(
                width = 2.dp,
                brush = Brush.linearGradient(DefaultRingColors),
                shape = CircleShape,
            )
            .padding(3.dp)
    } else {
        Modifier.size(size)
    }

    Box(
        modifier = modifier
            .then(ringModifier)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center,
    ) {
        if (!imageUrl.isNullOrBlank()) {
            AppAsyncImage(
                imageUrl = imageUrl,
                contentDescription = displayName,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                error = { InitialFallback(displayName = displayName) },
            )
        } else {
            InitialFallback(displayName = displayName)
        }
    }
}

@Composable
private fun InitialFallback(displayName: String) {
    val initial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}
