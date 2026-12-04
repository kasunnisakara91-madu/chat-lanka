package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ChatLankaDarkColorScheme = darkColorScheme(
    primary = PrimaryBlue,
    onPrimary = TextPrimary,
    primaryContainer = NavyElevated,
    onPrimaryContainer = AccentBlue,
    secondary = AccentBlue,
    onSecondary = NavyPrimary,
    secondaryContainer = NavySecondary,
    onSecondaryContainer = TextPrimary,
    tertiary = OnlineGreen,
    onTertiary = NavyPrimary,
    background = NavyPrimary,
    onBackground = TextPrimary,
    surface = NavySecondary,
    onSurface = TextPrimary,
    surfaceVariant = NavyElevated,
    onSurfaceVariant = TextSecondary,
    outline = NavyBorder,
    error = ErrorCoral,
    onError = TextPrimary,
)

private val ChatLankaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun ChatLankaTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = ChatLankaDarkColorScheme,
        typography = ChatLankaTypography,
        shapes = ChatLankaShapes,
        content = content,
    )
}
