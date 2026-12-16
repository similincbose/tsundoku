package app.tsundoku.book.reader.ui.addbook

import androidx.compose.runtime.Composable

sealed interface CoverPhotoResult {
    /** A JPEG already scaled down to cover size, upright whatever way the photo was taken. */
    data class Picked(val jpeg: ByteArray) : CoverPhotoResult
    data object Cancelled : CoverPhotoResult
    data class Failed(val message: String, val cause: Throwable? = null) : CoverPhotoResult
}

/** Longest side of a saved cover: sharp on the details page, about 100-200 KB. */
const val COVER_MAX_SIDE_PX = 1200
const val COVER_JPEG_QUALITY = 85

/**
 * Returns a function that opens the platform's photo picker. Android uses the
 * system photo picker and iOS PHPicker; neither needs a photo permission.
 */
@Composable
expect fun rememberCoverPhotoPicker(onResult: (CoverPhotoResult) -> Unit): () -> Unit
