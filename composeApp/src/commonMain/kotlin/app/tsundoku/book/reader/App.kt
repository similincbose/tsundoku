package app.tsundoku.book.reader

import app.tsundoku.book.reader.analytics.Analytics
import app.tsundoku.book.reader.analytics.LocalAnalytics
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import coil3.ImageLoader
import org.koin.compose.koinInject
import coil3.compose.setSingletonImageLoaderFactory
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import app.tsundoku.book.reader.ui.main.MainScreen
import app.tsundoku.book.reader.ui.settings.SettingsViewModel
import app.tsundoku.book.reader.ui.theme.BookTrackerTheme
import app.tsundoku.book.reader.ui.theme.SystemBarAppearance
import app.tsundoku.book.reader.ui.theme.shouldUseDarkTheme
import org.koin.compose.viewmodel.koinViewModel

/**
 * Owns the one SettingsViewModel instance for the whole app, so the theme
 * picked in Settings reaches every screen rather than only the Settings entry.
 */
@Composable
fun App() {
    // Covers load through Ktor on both platforms; Coil's default memory and
    // disk caches keep a scrolled-past cover from being fetched twice.
    setSingletonImageLoaderFactory { context ->
        ImageLoader.Builder(context)
            .components { add(KtorNetworkFetcherFactory()) }
            .crossfade(false)
            .build()
    }

    val settingsViewModel = koinViewModel<SettingsViewModel>()
    val settingsState by settingsViewModel.uiState

    val isDark = shouldUseDarkTheme(settingsState.themeMode)
    SystemBarAppearance(isDark)
    BookTrackerTheme(darkTheme = isDark) {
        // The Surface sets the content colour, so text and icons without an
        // explicit colour follow the theme instead of defaulting to black.
        Surface(color = MaterialTheme.colorScheme.background) {
            CompositionLocalProvider(LocalAnalytics provides koinInject<Analytics>()) {
                MainScreen(settingsViewModel = settingsViewModel)
            }
        }
    }
}
