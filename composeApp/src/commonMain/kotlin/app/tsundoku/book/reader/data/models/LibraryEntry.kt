package app.tsundoku.book.reader.data.models

import app.tsundoku.book.reader.utils.ReadingProgress
import kotlin.time.Instant

/** A book in the personal library together with everything the reader recorded about it. */
data class LibraryEntry(
    val book: Book,
    val status: ReadingStatus,
    val dateAdded: Instant,
    val dateStarted: Instant? = null,
    val dateFinished: Instant? = null,
    val currentPage: Int = 0,
    /** The reader's own page count; falls back to Open Library's when unset. */
    val totalPagesOverride: Int? = null,
    /** 0.25 to 5 stars in quarter steps, or null when unrated. */
    val rating: Double? = null,
    val notes: String? = null,
    val lastUpdated: Instant,
    val isOwned: Boolean = false,
    val isFavorite: Boolean = false,
    /** When the book joined Up next; null when it isn't queued. */
    val upNextSince: Instant? = null,
    val moods: Set<Mood> = emptySet(),
    /** Moods the reader named themselves, beyond the [Mood] list, in the order they were added. */
    val customMoods: List<String> = emptyList(),
    val pace: Pace? = null,
    /** The reader's own edition; [book] already shows its cover, ISBN and length. */
    val edition: Edition? = null,
    /** The reader's own labels, in the order they were added. */
    val tags: List<String> = emptyList(),
    /** Audiobooks count [currentPage] and [totalPagesOverride] in minutes. */
    val format: BookFormat = BookFormat.PRINT,
    val contentWarnings: List<String> = emptyList()
) {
    val isUpNext: Boolean get() = upNextSince != null

    /** Every mood as the reader sees it: the listed ones, then their own. */
    val moodLabels: List<String> get() = moods.map { it.label } + customMoods

    val workKey: String get() = book.workKey

    /** Pages, or minutes for an audiobook, whose length only the reader can give. */
    val totalPages: Int? get() = if (format.isAudio) totalPagesOverride else totalPagesOverride ?: book.pageCount

    /** Pages read when finished, for page statistics; audiobooks have none. */
    val pagesForStats: Int? get() = if (format.isAudio) null else totalPages

    val progressPercent: Int? get() = ReadingProgress.percent(currentPage, totalPages)

    /**
     * Applies a status change and the dates that go with it.
     *
     * Starting records the first start date only, so pausing and resuming keeps
     * the original; starting a finished book again is a re-read, which begins
     * today from page 0. Finishing stamps today and moves the bookmark to the
     * last page when the length is known. Earlier finishes are kept as
     * [FinishedRead]s by the repository, so leaving Finished loses nothing.
     */
    fun movedTo(newStatus: ReadingStatus, now: Instant): LibraryEntry {
        if (newStatus == status) return this
        return when (newStatus) {
            ReadingStatus.READING -> copy(
                status = newStatus,
                upNextSince = null,
                dateStarted = if (status == ReadingStatus.FINISHED) now else dateStarted ?: now,
                dateFinished = null,
                currentPage = if (status == ReadingStatus.FINISHED) 0 else currentPage,
                lastUpdated = now
            )

            ReadingStatus.FINISHED -> copy(
                status = newStatus,
                upNextSince = null,
                dateFinished = now,
                currentPage = totalPages ?: currentPage,
                lastUpdated = now
            )

            ReadingStatus.WANT_TO_READ,
            ReadingStatus.ON_HOLD,
            ReadingStatus.DROPPED -> copy(
                status = newStatus,
                dateFinished = null,
                lastUpdated = now
            )
        }
    }

    /**
     * Moves the bookmark. Logging a page on a book that is not being read means
     * the reader picked it up, so it becomes Currently Reading.
     */
    fun withProgress(page: Int, now: Instant): LibraryEntry {
        val bounded = totalPages?.let { page.coerceIn(0, it) } ?: page.coerceAtLeast(0)
        val reading = if (status == ReadingStatus.READING) this else movedTo(ReadingStatus.READING, now)
        return reading.copy(currentPage = bounded, lastUpdated = now)
    }

    fun withTotalPages(pages: Int?, now: Instant): LibraryEntry {
        val override = pages?.takeIf { it > 0 }
        val limit = override ?: book.pageCount
        return copy(
            totalPagesOverride = override,
            currentPage = limit?.let { currentPage.coerceAtMost(it) } ?: currentPage,
            lastUpdated = now
        )
    }

    /** Rounds to the nearest quarter star, so 3.9 becomes 4.0 and 0.1 becomes 0.25. */
    fun withRating(value: Double?, now: Instant): LibraryEntry =
        copy(rating = value?.let { roundToQuarter(it).coerceIn(MIN_RATING, MAX_RATING) }, lastUpdated = now)

    fun withOwned(owned: Boolean, now: Instant): LibraryEntry = copy(isOwned = owned, lastUpdated = now)

    fun withFavorite(favorite: Boolean, now: Instant): LibraryEntry = copy(isFavorite = favorite, lastUpdated = now)

    /** Queues the book, keeping its place if it is already queued. */
    fun withUpNext(queued: Boolean, now: Instant): LibraryEntry =
        copy(upNextSince = if (queued) upNextSince ?: now else null, lastUpdated = now)

    fun withMoods(value: Set<Mood>, now: Instant): LibraryEntry = copy(moods = value, lastUpdated = now)

    /**
     * Trims each mood, drops blanks, repeats and anything that names a listed
     * [Mood] (that one is toggled instead), and caps the length.
     */
    fun withCustomMoods(value: List<String>, now: Instant): LibraryEntry = copy(
        customMoods = cleanCustomMoods(value),
        lastUpdated = now
    )

    fun withPace(value: Pace?, now: Instant): LibraryEntry = copy(pace = value, lastUpdated = now)

    /** Trims each tag, drops blanks and case-insensitive repeats, and caps the length. */
    fun withTags(value: List<String>, now: Instant): LibraryEntry = copy(
        tags = value.map { it.trim().take(MAX_TAG_LENGTH) }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() },
        lastUpdated = now
    )

    /**
     * Switching between pages and minutes makes the bookmark and length
     * meaningless, so both start over; print and ebook share pages and keep them.
     */
    fun withFormat(value: BookFormat, now: Instant): LibraryEntry {
        if (value == format) return this
        val unitChanged = value.isAudio != format.isAudio
        return copy(
            format = value,
            currentPage = if (unitChanged) 0 else currentPage,
            totalPagesOverride = if (unitChanged) null else totalPagesOverride,
            lastUpdated = now
        ).let { if (unitChanged && it.status == ReadingStatus.FINISHED) it.copy(currentPage = it.totalPages ?: 0) else it }
    }

    fun withContentWarnings(value: List<String>, now: Instant): LibraryEntry = copy(
        contentWarnings = value.map { it.trim().take(ContentWarnings.MAX_LENGTH) }.filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() },
        lastUpdated = now
    )

    fun withNotes(value: String, now: Instant): LibraryEntry =
        copy(notes = value.trim().ifEmpty { null }, lastUpdated = now)

    companion object {
        const val MIN_RATING = 0.25
        const val MAX_RATING = 5.0
        const val RATING_STEP = 0.25

        /** Up next is a short list on purpose: what to read next, not a second shelf. */
        const val UP_NEXT_LIMIT = 5
        const val MAX_TAG_LENGTH = 30
        const val MAX_MOOD_LENGTH = 30

        fun cleanCustomMoods(value: List<String>): List<String> =
            value.map { it.replace('\n', ' ').trim().take(MAX_MOOD_LENGTH) }
                .filter { it.isNotEmpty() && Mood.matching(it) == null }
                .distinctBy { it.lowercase() }

        fun roundToQuarter(value: Double): Double = kotlin.math.round(value / RATING_STEP) * RATING_STEP

        fun create(book: Book, status: ReadingStatus, now: Instant): LibraryEntry =
            LibraryEntry(book = book, status = ReadingStatus.WANT_TO_READ, dateAdded = now, lastUpdated = now)
                .movedTo(status, now)
    }
}

/** One logged progress update. */
data class ProgressEntry(
    val id: Long,
    val workKey: String,
    val page: Int,
    val recordedAt: Instant,
    val note: String?
)

/** One completed reading of a book. A book read twice has two. */
data class FinishedRead(
    val id: Long,
    val workKey: String,
    val dateStarted: Instant?,
    val dateFinished: Instant
)
