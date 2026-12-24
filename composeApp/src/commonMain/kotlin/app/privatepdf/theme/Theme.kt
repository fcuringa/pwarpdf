package app.privatepdf.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme as materialDarkColorScheme
import androidx.compose.material3.lightColorScheme as materialLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.privatepdf.data.AccentColor
import app.privatepdf.data.AppPlatform
import app.privatepdf.data.AppSettings
import app.privatepdf.data.ThemeMode
import com.slapps.cupertino.adaptive.AdaptiveTheme
import com.slapps.cupertino.adaptive.CupertinoThemeSpec
import com.slapps.cupertino.adaptive.ExperimentalAdaptiveApi
import com.slapps.cupertino.adaptive.MaterialThemeSpec
import com.slapps.cupertino.adaptive.Theme
import com.slapps.cupertino.theme.darkColorScheme as cupertinoDarkColorScheme
import com.slapps.cupertino.theme.lightColorScheme as cupertinoLightColorScheme

@OptIn(ExperimentalAdaptiveApi::class)
@Composable
fun PrivatePdfTheme(
    settings: AppSettings,
    platform: AppPlatform,
    darkTheme: Boolean = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    },
    content: @Composable () -> Unit,
) {
    val ios = platform == AppPlatform.IOS
    val defaultPrimary = if (ios) CupertinoColors.Primary else MaterialColors.Primary
    val primary = when (settings.accentColor) {
        AccentColor.PLATFORM -> defaultPrimary
        AccentColor.BLUE -> Color(0xFF007AFF)
        AccentColor.PURPLE -> Color(0xFF6750A4)
        AccentColor.GREEN -> Color(0xFF30B35A)
    }
    val background = if (ios) CupertinoColors.Background else MaterialColors.Background
    val darkBackground = if (ios) CupertinoColors.BackgroundDark else MaterialColors.BackgroundDark
    val surface = if (ios) CupertinoColors.Surface else MaterialColors.Surface
    val darkSurface = if (ios) CupertinoColors.SurfaceDark else MaterialColors.SurfaceDark
    val onPrimary = Color.White
    val materialColors = if (darkTheme) {
        materialDarkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            background = darkBackground,
            onBackground = Color.White,
            surface = darkSurface,
            onSurface = Color.White,
            surfaceVariant = Color(0xFF49454F),
            onSurfaceVariant = Color(0xFFCAC4D0),
            error = MaterialColors.ErrorDark,
        )
    } else {
        materialLightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            background = background,
            onBackground = MaterialColors.TextPrimary,
            surface = surface,
            onSurface = MaterialColors.TextPrimary,
            surfaceVariant = Color(0xFFE7E0EC),
            onSurfaceVariant = MaterialColors.TextSecondary,
            error = MaterialColors.Error,
        )
    }
    val cupertinoColors = if (darkTheme) {
        cupertinoDarkColorScheme(
            accent = primary,
            systemGroupedBackground = darkBackground,
            systemBackground = darkSurface,
        )
    } else {
        cupertinoLightColorScheme(
            accent = primary,
            systemGroupedBackground = background,
            systemBackground = surface,
        )
    }
    val shapes = Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(12.dp),
        large = RoundedCornerShape(16.dp),
        extraLarge = RoundedCornerShape(24.dp),
    )

    AdaptiveTheme(
        target = if (ios) Theme.Cupertino else Theme.Material3,
        material = MaterialThemeSpec(colorScheme = materialColors, shapes = shapes),
        cupertino = CupertinoThemeSpec(colorScheme = cupertinoColors),
        content = content,
    )
}

@Composable
fun PrivatePdfPreviewTheme(content: @Composable () -> Unit) {
    MaterialTheme(content = content)
}
