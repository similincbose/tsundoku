package app.tsundoku.book.reader.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

// Paper and board: small radii throughout. Covers get their own near-square
// corner so they read as physical books rather than app tiles.
val Shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp)
)

// One radius on all four corners: Android can only clip and shadow a rounded
// rect cheaply when the corners match. Mixed radii (a tighter spine side) turn
// every cover into a path clip plus a path shadow, which overloaded the GPU and
// dropped most frames while scrolling on low-end phones.
val CoverShape = RoundedCornerShape(3.dp)
