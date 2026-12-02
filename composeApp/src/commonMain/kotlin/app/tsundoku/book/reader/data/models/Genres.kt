package app.tsundoku.book.reader.data.models

/**
 * Reads genres out of Open Library subjects, which mix genres ("Romance",
 * "Thriller") with cataloguing notes ("Accessible book"), qualified headings
 * ("Fiction, science fiction, general") and lists a copy has been on.
 */
object Genres {

    private const val MAX_LENGTH = 26

    /** Subjects that name a format, a library programme or a reading level rather than a kind of book. */
    private val NOT_GENRES = setOf(
        "fiction", "general", "accessible book", "protected daisy", "in library", "lending library",
        "large type books", "open library staff picks", "english language", "reading level-grade 11",
        "reading level-grade 12", "translations into english", "long now manual for civilization",
        "american literature", "english literature", "literature", "novel", "novels", "books and reading"
    )

    /** Lists, prizes and clubs a book has been on: true of the copy, not of the kind of book. */
    private val LIST_MARKERS = listOf("new york times", "nyt", "bestseller", "best seller", "award", "prize", "book club", "staff pick")

    /** A book's genres, in Open Library's order, as "Sentence case" labels. */
    fun of(book: Book): List<String> = book.subjects
        .map { it.trim() }
        .filter { subject ->
            subject.length in 3..MAX_LENGTH &&
                subject.none { it == ',' || it == ':' || it == '(' || it == '/' } &&
                "--" !in subject &&
                subject.lowercase() !in NOT_GENRES &&
                LIST_MARKERS.none { subject.lowercase().contains(it) }
        }
        .map { subject -> subject.lowercase().replaceFirstChar { it.uppercase() } }
        .distinct()

    /** The /subjects/{slug}.json form of a genre: "Man-woman relationships" -> "man-woman_relationships". */
    fun slug(genre: String): String = genre.trim().lowercase().replace(Regex("\\s+"), "_")
}
