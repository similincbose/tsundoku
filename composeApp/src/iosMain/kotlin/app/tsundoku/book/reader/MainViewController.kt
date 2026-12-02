package app.tsundoku.book.reader

import androidx.compose.ui.window.ComposeUIViewController
import app.tsundoku.book.reader.di.initKoin

fun MainViewController() = ComposeUIViewController(
    configure = { initKoin() }
) {
    App()
}
