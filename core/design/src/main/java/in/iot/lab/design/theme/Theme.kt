package `in`.iot.lab.design.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

private val GlassColorScheme = darkColorScheme(
    primary                = primaryColor,
    onPrimary              = onPrimaryColor,
    primaryContainer       = primaryContainerColor,
    onPrimaryContainer     = onPrimaryContainerColor,
    secondary              = secondaryColor,
    onSecondary            = onSecondaryColor,
    secondaryContainer     = secondaryContainerColor,
    onSecondaryContainer   = onSecondaryContainerColor,
    tertiary               = tertiaryColor,
    onTertiary             = onTertiaryColor,
    tertiaryContainer      = tertiaryContainerColor,
    onTertiaryContainer    = onTertiaryContainerColor,
    background             = backgroundColor,
    onBackground           = onBackgroundColor,
    surface                = surfaceColor,
    onSurface              = onSurfaceColor,
    surfaceVariant         = surfaceVariantColor,
    onSurfaceVariant       = onSurfaceVariantColor,
    error                  = errorColor,
    onError                = onErrorColor,
    errorContainer         = errorContainerColor,
    onErrorContainer       = onErrorContainerColor
)

@Composable
fun CustomAppTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GlassColorScheme,
        shapes      = Shapes,
        typography  = Typography
    ) {
        // Screens draw on transparent containers, where Material would fall back to black text.
        CompositionLocalProvider(LocalContentColor provides onBackgroundColor, content = content)
    }
}