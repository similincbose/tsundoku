package app.tsundoku.book.reader.data.models

/**
 * A subject the app offers for browsing. The list is ours; the books behind
 * each one come live from Open Library's /subjects/{slug}.json.
 */
data class Subject(val slug: String, val label: String) {

    companion object {
        val featured = listOf(
            Subject("fiction", "Fiction"),
            Subject("fantasy", "Fantasy"),
            Subject("science_fiction", "Science Fiction"),
            Subject("mystery_and_detective_stories", "Mystery"),
            Subject("romance", "Romance"),
            Subject("historical_fiction", "Historical Fiction"),
            Subject("biography", "Biography"),
            Subject("history", "History"),
            Subject("philosophy", "Philosophy"),
            Subject("poetry", "Poetry"),
            Subject("psychology", "Psychology"),
            Subject("science", "Science")
        )
    }
}
