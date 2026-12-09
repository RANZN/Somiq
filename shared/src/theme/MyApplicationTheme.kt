package com.ranjan.somiq.presentation.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) {
        darkColorScheme(
            primary = SomiqRose,
            onPrimary = Color.White,
            primaryContainer = Color(0xFF331823),
            onPrimaryContainer = Color(0xFFFFD9E0),
            secondary = SomiqIndigoLight,
            onSecondary = Color.Black,
            secondaryContainer = Color(0xFF232742),
            tertiary = SomiqGold,
            background = SomiqDarkBackground,
            onBackground = SomiqDarkOnSurface,
            surface = SomiqDarkSurface,
            onSurface = SomiqDarkOnSurface,
            surfaceVariant = SomiqDarkSurfaceVariant,
            onSurfaceVariant = SomiqDarkOnSurfaceMuted,
            outline = SomiqDarkOutline,
            outlineVariant = SomiqDarkOutline,
            error = Color(0xFFFF5C77),
        )
    } else {
        lightColorScheme(
            primary = SomiqRose,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFE5EA),
            onPrimaryContainer = Color(0xFF5C0018),
            secondary = SomiqIndigo,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFE8EAFF),
            tertiary = SomiqGold,
            background = SomiqLightBackground,
            onBackground = SomiqLightOnSurface,
            surface = SomiqLightSurface,
            onSurface = SomiqLightOnSurface,
            surfaceVariant = SomiqLightSurfaceVariant,
            onSurfaceVariant = SomiqLightOnSurfaceMuted,
            outline = SomiqLightOutline,
            outlineVariant = SomiqLightOutline,
            error = Color(0xFFE11D48),
        )
    }

    val fontFamily = FontFamily.Default
    val defaultTypography = Typography()
    val typography = Typography(
        displayLarge = defaultTypography.displayLarge.copy(fontFamily = fontFamily),
        displayMedium = defaultTypography.displayMedium.copy(fontFamily = fontFamily),
        displaySmall = defaultTypography.displaySmall.copy(fontFamily = fontFamily),
        headlineLarge = defaultTypography.headlineLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.Bold),
        headlineMedium = defaultTypography.headlineMedium.copy(fontFamily = fontFamily, fontWeight = FontWeight.Bold),
        headlineSmall = defaultTypography.headlineSmall.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
        titleLarge = defaultTypography.titleLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.Bold),
        titleMedium = defaultTypography.titleMedium.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
        titleSmall = defaultTypography.titleSmall.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
        bodyLarge = defaultTypography.bodyLarge.copy(fontFamily = fontFamily),
        bodyMedium = defaultTypography.bodyMedium.copy(fontFamily = fontFamily),
        bodySmall = defaultTypography.bodySmall.copy(fontFamily = fontFamily),
        labelLarge = defaultTypography.labelLarge.copy(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold),
        labelMedium = defaultTypography.labelMedium.copy(fontFamily = fontFamily, fontWeight = FontWeight.Medium),
        labelSmall = defaultTypography.labelSmall.copy(fontFamily = fontFamily),
    )
    val shapes = Shapes(
        small = RoundedCornerShape(10.dp),
        medium = RoundedCornerShape(16.dp),
        large = RoundedCornerShape(24.dp)
    )

    MaterialTheme(
        colorScheme = colors,
        typography = typography,
        shapes = shapes,
        content = content,
    )
}
