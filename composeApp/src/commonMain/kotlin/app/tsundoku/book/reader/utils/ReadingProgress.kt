package app.tsundoku.book.reader.utils

/**
 * Progress maths in one place so the home card, library row and tracker can
 * never disagree about how far through a book the reader is.
 */
object ReadingProgress {

    sealed interface PageCheck {
        data class Valid(val page: Int) : PageCheck
        data object NotANumber : PageCheck
        data object Negative : PageCheck
        data class BeyondEnd(val totalPages: Int) : PageCheck
    }

    /**
     * Progress = (current page / total pages) x 100, rounded down so a book only
     * reads 100% once the last page is actually reached. Null when the page
     * count is unknown, because a guessed percentage is worse than none.
     */
    fun percent(currentPage: Int, totalPages: Int?): Int? {
        if (totalPages == null || totalPages <= 0) return null
        val page = currentPage.coerceIn(0, totalPages)
        return (page * 100L / totalPages).toInt()
    }

    /** Fraction for progress bars, 0f..1f, or null when the page count is unknown. */
    fun fraction(currentPage: Int, totalPages: Int?): Float? =
        percent(currentPage, totalPages)?.let { it / 100f }

    fun pagesLeft(currentPage: Int, totalPages: Int?): Int? {
        if (totalPages == null || totalPages <= 0) return null
        return (totalPages - currentPage).coerceAtLeast(0)
    }

    /** Validates what the reader typed into the page field. */
    fun checkPage(input: String, totalPages: Int?): PageCheck {
        val page = input.trim().toIntOrNull() ?: return PageCheck.NotANumber
        return when {
            page < 0 -> PageCheck.Negative
            totalPages != null && totalPages > 0 && page > totalPages -> PageCheck.BeyondEnd(totalPages)
            else -> PageCheck.Valid(page)
        }
    }

    /** A page count must be a positive whole number; anything else is rejected. */
    fun parseTotalPages(input: String): Int? = input.trim().toIntOrNull()?.takeIf { it > 0 }
}
