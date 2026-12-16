package app.tsundoku.book.reader.ui.library

import app.tsundoku.book.reader.data.models.LibraryEntry
import app.tsundoku.book.reader.data.models.ReadingStatus

/** What the Library is narrowed to: a shelf, or one of the reader's own marks. */
sealed interface LibraryFilter {
    val key: String
    val label: String
    fun matches(entry: LibraryEntry): Boolean

    /** For analytics, which must not see the names readers give their tags. */
    val eventName: String get() = if (this is Tag) "tag" else key.lowercase()

    data object All : LibraryFilter {
        override val key = "ALL"
        override val label = "All Books"
        override fun matches(entry: LibraryEntry) = true
    }

    data class Shelf(val status: ReadingStatus) : LibraryFilter {
        override val key: String get() = status.name
        override val label: String get() = status.label
        override fun matches(entry: LibraryEntry) = entry.status == status
    }

    data object UpNext : LibraryFilter {
        override val key = "UP_NEXT"
        override val label = "Up next"
        override fun matches(entry: LibraryEntry) = entry.isUpNext
    }

    data object Owned : LibraryFilter {
        override val key = "OWNED"
        override val label = "Owned"
        override fun matches(entry: LibraryEntry) = entry.isOwned
    }

    data object Favorites : LibraryFilter {
        override val key = "FAVORITES"
        override val label = "Favourites"
        override fun matches(entry: LibraryEntry) = entry.isFavorite
    }

    data object FiveStars : LibraryFilter {
        override val key = "FIVE_STARS"
        override val label = "Five-star reads"
        override fun matches(entry: LibraryEntry) = entry.rating == LibraryEntry.MAX_RATING
    }

    /** One of the reader's own tags; matching ignores case. */
    data class Tag(val name: String) : LibraryFilter {
        override val key: String get() = TAG_PREFIX + name
        override val label: String get() = name
        override fun matches(entry: LibraryEntry) = entry.tags.any { it.equals(name, ignoreCase = true) }
    }

    companion object {
        private const val TAG_PREFIX = "TAG:"

        /** Chip order: everything, the shelves, the reader's own marks, then their tags. */
        val options: List<LibraryFilter> =
            listOf(All) + ReadingStatus.entries.map(::Shelf) + listOf(UpNext, Owned, Favorites, FiveStars)

        /** [options] plus a chip for each tag used in [entries], alphabetically. */
        fun optionsFor(entries: List<LibraryEntry>): List<LibraryFilter> =
            options + entries.flatMap { it.tags }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }.map(::Tag)

        fun fromKey(key: String?): LibraryFilter = when {
            key == null -> All
            key.startsWith(TAG_PREFIX) -> Tag(key.removePrefix(TAG_PREFIX))
            else -> options.firstOrNull { it.key == key } ?: All
        }
    }
}
