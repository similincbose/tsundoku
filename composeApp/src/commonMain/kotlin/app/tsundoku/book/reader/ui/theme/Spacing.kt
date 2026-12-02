package app.tsundoku.book.reader.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Centralized spacing scale so screens don't invent their own dp values. */
object Spacing {
    val xxs: Dp = 4.dp
    val xs: Dp = 8.dp
    val sm: Dp = 12.dp
    val md: Dp = 16.dp
    val lg: Dp = 24.dp
    val xl: Dp = 32.dp
    val xxl: Dp = 48.dp

    /** Horizontal margin every screen uses for its content column. */
    val screen: Dp = 20.dp

    /** Breathing room below the last row of a tab screen, above the tab bar. */
    val bottomBarClearance: Dp = 32.dp
}
