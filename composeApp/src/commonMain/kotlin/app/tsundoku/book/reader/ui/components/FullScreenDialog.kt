package app.tsundoku.book.reader.ui.components

import androidx.compose.ui.window.DialogProperties

/**
 * Dialog properties for content that should cover the whole screen, system
 * bars included. Android needs its window told not to fit the bars; iOS
 * dialogs already span the screen.
 */
expect fun fullScreenDialogProperties(): DialogProperties
