package app.tsundoku.book.reader.data.models

/** Where a book sits in the reader's life. Stored by [name], so never rename an entry. */
enum class ReadingStatus(val label: String) {
    WANT_TO_READ("Want to Read"),
    READING("Currently Reading"),
    FINISHED("Finished"),
    ON_HOLD("On Hold"),
    DROPPED("Dropped");

    companion object {
        fun fromName(name: String): ReadingStatus =
            entries.firstOrNull { it.name == name } ?: WANT_TO_READ
    }
}
