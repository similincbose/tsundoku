package app.tsundoku.book.reader.data.models

/** The title and authors of a book, from outside Open Library, used to find it there. */
data class TitleHint(val title: String, val authors: List<String>) {
    /** What to search Open Library for: the title, then the first author. */
    val searchText: String get() = listOfNotNull(title, authors.firstOrNull()).joinToString(" ")

    /** Whether a search result is this book: same title, and an author in common when both list one. */
    fun matches(book: BookSummary): Boolean {
        if (!book.title.trim().equals(title.trim(), ignoreCase = true)) return false
        if (authors.isEmpty() || book.authors.isEmpty()) return true
        val wanted = authors.map { it.lowercase() }.toSet()
        return book.authors.any { it.lowercase() in wanted }
    }
}
