package app.tsundoku.book.reader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import app.tsundoku.book.reader.data.local.preference.AppPreference

private val LightColors = lightColorScheme(
    primary = Oxblood,
    onPrimary = PaperRaised,
    primaryContainer = OxbloodSoft,
    onPrimaryContainer = Oxblood,
    secondary = InkMuted,
    onSecondary = PaperRaised,
    secondaryContainer = PaperContainer,
    onSecondaryContainer = Ink,
    tertiary = Brass,
    onTertiary = PaperRaised,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = PaperContainerLow,
    onSurfaceVariant = InkMuted,
    outline = InkSubtle,
    outlineVariant = Rule,
    error = ErrorRed,
    onError = PaperRaised,
    surfaceContainerLowest = PaperContainerLowest,
    surfaceContainerLow = PaperContainerLow,
    surfaceContainer = PaperContainer,
    surfaceContainerHigh = PaperContainerHigh,
    surfaceContainerHighest = PaperContainerHighest
)

private val DarkColors = darkColorScheme(
    primary = OxbloodLight,
    onPrimary = OxbloodDeep,
    primaryContainer = OxbloodDeep,
    onPrimaryContainer = OxbloodLight,
    secondary = OnNightMuted,
    onSecondary = Night,
    secondaryContainer = NightContainerHigh,
    onSecondaryContainer = OnNight,
    tertiary = BrassLight,
    onTertiary = Night,
    background = Night,
    onBackground = OnNight,
    surface = Night,
    onSurface = OnNight,
    surfaceVariant = NightContainerLow,
    onSurfaceVariant = OnNightMuted,
    outline = OnNightMuted,
    outlineVariant = RuleDark,
    error = ErrorRedLight,
    onError = Night,
    surfaceContainerLowest = NightContainerLowest,
    surfaceContainerLow = NightContainerLow,
    surfaceContainer = NightContainer,
    surfaceContainerHigh = NightContainerHigh,
    surfaceContainerHighest = NightContainerHighest
)

/** Whether the app is currently drawn dark, for the few places colour alone can't decide. */
val LocalIsDarkTheme = staticCompositionLocalOf { false }

/** The raised surface used for sheets and the floating tab bar. */
val raisedSurface: Color
    @Composable get() = if (LocalIsDarkTheme.current) NightRaised else PaperRaised

/** Resolves the user's theme choice against the system setting. */
@Composable
fun shouldUseDarkTheme(themeMode: String): Boolean = when (themeMode) {
    AppPreference.THEME_LIGHT -> false
    AppPreference.THEME_DARK -> true
    else -> isSystemInDarkTheme()
}

@Composable
fun BookTrackerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = Typography,
            shapes = Shapes,
            content = content
        )
    }
}
