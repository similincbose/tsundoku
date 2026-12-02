package app.tsundoku.book.reader.ui.theme

import androidx.compose.runtime.Composable

/**
 * Keeps the status bar icons readable against the app's own theme, which can
 * differ from the system's when the reader picks Light or Dark in Settings.
 */
@Composable
expect fun SystemBarAppearance(isDark: Boolean)
