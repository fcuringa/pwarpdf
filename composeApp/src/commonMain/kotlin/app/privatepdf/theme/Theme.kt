package app.privatepdf.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColorScheme = lightColorScheme(
    primary = MaterialColors.Primary,
    background = MaterialColors.Background,
    surface = MaterialColors.Surface,
    onPrimary = MaterialColors.OnPrimary,
    onBackground = MaterialColors.TextPrimary,
    onSurface = MaterialColors.TextPrimary,
    error = MaterialColors.Error,
)

private val DarkColorScheme = darkColorScheme(
    primary = MaterialColors.PrimaryDark,
    background = MaterialColors.BackgroundDark,
    surface = MaterialColors.SurfaceDark,
    onPrimary = MaterialColors.OnPrimaryDark,
    onBackground = MaterialColors.TextPrimaryDark,
    onSurface = MaterialColors.TextPrimaryDark,
    error = MaterialColors.ErrorDark,
)

@Composable
fun PrivatePdfTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // TODO: Detect platform and apply Cupertino theme on iOS
    // using compose-cupertino's adaptive theme.
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
