package app.tsundoku.book.reader.data.repo

import com.skydoves.sandwich.ApiResponse
import com.skydoves.sandwich.getOrNull
import com.skydoves.sandwich.mapSuccess
import app.tsundoku.book.reader.data.models.Book
import app.tsundoku.book.reader.data.local.cache.PageCache
import app.tsundoku.book.reader.data.models.BookPage
import app.tsundoku.book.reader.data.models.BookSummary
import app.tsundoku.book.reader.data.models.DataSource
import app.tsundoku.book.reader.data.models.Edition
import app.tsundoku.book.reader.data.models.EbookOffer
import app.tsundoku.book.reader.data.models.GOOGLE_KEY_PREFIX
import app.tsundoku.book.reader.data.models.isGoogleBooksKey
import app.tsundoku.book.reader.data.models.isOpenLibraryKey
import app.tsundoku.book.reader.data.models.toGoogleVolumeId
import app.tsundoku.book.reader.data.models.SeriesLabel
import app.tsundoku.book.reader.data.models.StoreInfo
import app.tsundoku.book.reader.data.models.TitleHint
import app.tsundoku.book.reader.data.models.toEdition
import app.tsundoku.book.reader.data.models.toBareKey
import app.tsundoku.book.reader.data.models.toBook
import app.tsundoku.book.reader.data.models.toSummary
import app.tsundoku.book.reader.data.remote.apis.GoogleBooksApis
import app.tsundoku.book.reader.data.remote.apis.OpenLibraryApis
import app.tsundoku.book.reader.data.remote.apis.OpenLibraryApis.SearchField
import app.tsundoku.book.reader.data.remote.response.GoogleVolume
import app.tsundoku.book.reader.data.remote.response.WorkResponse
import app.tsundoku.book.reader.utils.htmlToPlainText
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/**
 * Single source of book data for search, discovery and details: Open Library
 * first, with Google Books filling gaps and finding books Open Library lacks.
 *
 * Responses are cached in memory for [CACHE_TTL_MILLIS]: Open Library asks
 * clients to go easy on it, and flipping between tabs or reopening a book
 * should not cost another request.
 */
class BookRepository(
    private val apis: OpenLibraryApis,
    private val googleBooks: GoogleBooksApis? = null,
    private val pageCache: PageCache? = null,
    private val clock: Clock = Clock.System
) {

    companion object {
        const val PAGE_SIZE = 20
        private const val CACHE_TTL_MILLIS = 10 * 60 * 1000L
        private const val MAX_CACHE_ENTRIES = 60
        private const val MAX_REDIRECTS = 3

        /** Subject listings are ranked by all-time popularity and barely move day to day. */
        private val SUBJECT_SAVED_FOR = 24.hours
        private const val EDITIONS_PAGE_SIZE = 100
        private const val MAX_EDITIONS = 500

        /** Fewer Open Library results than this on a first page, and Google Books is asked too. */
        private const val GOOGLE_FALLBACK_BELOW = 5
    }

    /**
     * [savedFor]: how long a trending list stays fresh on the device. Open
     * Library sends no cache headers; the times follow how fast each list moves.
     */
    enum class TrendingPeriod(val path: String, val label: String, val savedFor: Duration) {
        DAILY("daily", "Today", 1.hours),
        WEEKLY("weekly", "This week", 6.hours),
        MONTHLY("monthly", "This month", 24.hours)
    }

    private data class Cached(val value: Any, val storedAtMillis: Long)

    private val cacheMutex = Mutex()
    private val cache = LinkedHashMap<String, Cached>()

    /** [page] is 1-based, matching search.json. */
    suspend fun search(query: String, field: SearchField, page: Int): ApiResponse<BookPage> {
        val trimmed = query.trim()
        val cacheKey = "search:${field.name}:${trimmed.lowercase()}:$page"
        cached<BookPage>(cacheKey)?.let { return ApiResponse.Success(it) }

        val openLibrary = apis.search(query = trimmed, field = field, page = page, limit = PAGE_SIZE)
            .mapSuccess {
                val books = docs.mapNotNull { it.toSummary() }.distinctBy { it.workKey }
                BookPage(
                    books = books,
                    totalCount = numFound,
                    hasMore = (page - 1) * PAGE_SIZE + docs.size < numFound && docs.isNotEmpty()
                )
            }
        val olPage = (openLibrary as? ApiResponse.Success)?.data
        val wantsGoogle = page == 1 && field != SearchField.ISBN &&
            (olPage == null || olPage.books.size < GOOGLE_FALLBACK_BELOW || trimmed.hasNonLatinLetters())
        val google = if (wantsGoogle) searchGoogle(trimmed, field) else emptyList()

        val result = when {
            olPage != null -> {
                val known = olPage.books.flatMap { listOfNotNull(it.isbn, it.title.matchKey()) }.toSet()
                val extra = google.filter { it.isbn !in known && it.title.matchKey() !in known }
                olPage.copy(books = olPage.books + extra, totalCount = olPage.totalCount + extra.size)
            }
            google.isNotEmpty() -> BookPage(books = google, totalCount = google.size, hasMore = false)
            else -> return openLibrary
        }
        store(cacheKey, result)
        return ApiResponse.Success(result)
    }

    /**
     * Books from Google Books for a search Open Library answered thinly. Open
     * Library is weak on regional-language books (Malayalam, for one), which
     * Google lists well. Empty when there's no key or Google fails: these only
     * ever add to a search.
     */
    private suspend fun searchGoogle(query: String, field: SearchField): List<BookSummary> {
        val google = googleBooks?.takeIf { it.isEnabled } ?: return emptyList()
        val quoted = query.replace("\"", "")
        val googleQuery = when (field) {
            SearchField.TITLE -> "intitle:\"$quoted\""
            SearchField.AUTHOR -> "inauthor:\"$quoted\""
            else -> query
        }
        return (google.searchBooks(googleQuery, maxResults = PAGE_SIZE) as? ApiResponse.Success)
            ?.data?.items.orEmpty()
            .mapNotNull { it.toSummary() }
            .distinctBy { it.workKey }
    }

    /** A Google Books volume's details. Its key is the volume id behind [GOOGLE_KEY_PREFIX]. */
    private suspend fun getGoogleDetails(workKey: String): ApiResponse<Book> {
        val google = googleBooks?.takeIf { it.isEnabled }
            ?: return ApiResponse.Failure.Exception(IllegalStateException("Google Books isn't set up"))
        val response = google.getVolume(
            workKey.toGoogleVolumeId(),
            fields = "id,volumeInfo(title,authors,publisher,publishedDate,description,pageCount,printedPageCount,categories,industryIdentifiers,imageLinks/thumbnail)"
        )
        val volume = (response as? ApiResponse.Success)?.data
        if (volume == null) {
            @Suppress("UNCHECKED_CAST")
            return response as ApiResponse<Book>
        }
        val book = volume.toBook()
            ?: return ApiResponse.Failure.Exception(NoSuchElementException("Google Books has no title for $workKey"))
        store("work:$workKey", book)
        return ApiResponse.Success(book)
    }

    suspend fun getTrending(period: TrendingPeriod, limit: Int = PAGE_SIZE): ApiResponse<BookPage> {
        val cacheKey = "trending:${period.path}:$limit"
        cached<BookPage>(cacheKey)?.let { return ApiResponse.Success(it) }

        return savedOrFetched(cacheKey, period.savedFor) {
            apis.getTrending(period = period.path, limit = limit)
                .mapSuccess {
                    val books = works.mapNotNull { it.toSummary() }.distinctBy { it.workKey }
                    BookPage(books = books, totalCount = books.size, hasMore = false)
                }
        }
    }

    /** [subject] is Open Library's subject slug, e.g. "science_fiction". */
    suspend fun getSubject(subject: String, offset: Int): ApiResponse<BookPage> {
        val cacheKey = "subject:$subject:$offset"
        cached<BookPage>(cacheKey)?.let { return ApiResponse.Success(it) }

        return savedOrFetched(cacheKey, SUBJECT_SAVED_FOR) {
            apis.getSubject(subject = subject, offset = offset, limit = PAGE_SIZE)
                .mapSuccess {
                    BookPage(
                        books = works.mapNotNull { it.toSummary() }.distinctBy { it.workKey },
                        totalCount = workCount,
                        hasMore = offset + works.size < workCount && works.isNotEmpty()
                    )
                }
        }
    }

    /**
     * A listing from the device when the saved copy is younger than [savedFor],
     * otherwise from Open Library (and saved again). If Open Library can't be
     * reached, an older saved copy is still better than an error; it comes back
     * marked with when it was saved.
     */
    private suspend fun savedOrFetched(
        key: String,
        savedFor: Duration,
        fetch: suspend () -> ApiResponse<BookPage>
    ): ApiResponse<BookPage> {
        val saved = pageCache?.get(key)
        if (saved != null && clock.now() - saved.storedAt < savedFor) {
            store(key, saved.page)
            return ApiResponse.Success(saved.page)
        }
        return when (val response = fetch()) {
            is ApiResponse.Success -> {
                store(key, response.data)
                pageCache?.put(key, response.data)
                response
            }
            is ApiResponse.Failure -> saved
                ?.let { ApiResponse.Success(it.page.copy(savedAtMillis = it.storedAt.toEpochMilliseconds())) }
                ?: response
        }
    }

    /**
     * Full details for a work. The work record is required; the search entry
     * and cover edition only enrich it, so a failure there still returns a book.
     */
    suspend fun getDetails(workKey: String): ApiResponse<Book> {
        val key = workKey.toBareKey()
        val cacheKey = "work:$key"
        cached<Book>(cacheKey)?.let { return ApiResponse.Success(it) }
        if (key.isGoogleBooksKey) return getGoogleDetails(key)

        val workResponse = resolveWork(key)
        if (workResponse !is ApiResponse.Success) {
            @Suppress("UNCHECKED_CAST")
            return workResponse as ApiResponse<Book>
        }
        val work = workResponse.data
        val resolvedKey = work.key.toBareKey()

        // The edition key comes from the search entry, so these two run in order.
        val doc = apis.searchByWorkKey(resolvedKey).getOrNull()?.docs?.firstOrNull()
        val edition = doc?.coverEditionKey?.let { apis.getEdition(it).getOrNull() }
        val book = work.toBook(doc = doc, edition = edition)

        store(cacheKey, book)
        return ApiResponse.Success(book)
    }

    /**
     * [book] with a missing page count or description filled from Google
     * Books, or [book] itself when nothing is missing or Google has nothing.
     * Kept apart from [getDetails] so a book page never waits on Google, and
     * the outcome (a miss included) is remembered so it isn't asked again.
     */
    suspend fun fillGaps(book: Book): Book {
        // A Google Books volume already has everything Google knows about it
        if (book.workKey.isGoogleBooksKey) return book
        if (book.pageCount != null && book.description != null) return book
        val cacheKey = "gaps:${book.workKey}:${book.isbn}"
        cached<Book>(cacheKey)?.let { return it }
        val filled = fillGapsFromGoogle(book)
        store(cacheKey, filled)
        return filled
    }

    /**
     * Fills a missing page count or description from Google Books, leaving
     * everything Open Library has untouched. The page count is only taken from
     * the same ISBN, since another edition's length would mislead the tracker;
     * a description can come from any edition with the same title and author.
     */
    private suspend fun fillGapsFromGoogle(book: Book): Book {
        val google = googleBooks?.takeIf { it.isEnabled } ?: return book
        if (book.pageCount != null && book.description != null) return book

        val byIsbn = book.isbn?.let { isbn ->
            val id = (google.search("isbn:$isbn", fields = "items(id)") as? ApiResponse.Success)
                ?.data?.items?.firstOrNull()?.id
            id?.let { (google.getVolume(it) as? ApiResponse.Success)?.data?.volumeInfo }
        }
        val pages = book.pageCount ?: (byIsbn?.printedPageCount ?: byIsbn?.pageCount)?.takeIf { it > 0 }
        val description = book.description
            ?: byIsbn?.description?.htmlToPlainText()?.takeIf { it.isNotBlank() }
            ?: descriptionByTitle(google, book)

        return book.copy(
            pageCount = pages,
            pageCountSource = if (book.pageCount == null && pages != null) DataSource.GOOGLE_BOOKS else book.pageCountSource,
            description = description,
            descriptionSource = if (book.description == null && description != null) DataSource.GOOGLE_BOOKS else book.descriptionSource
        )
    }

    private suspend fun descriptionByTitle(google: GoogleBooksApis, book: Book): String? {
        return (google.search(titleAndAuthorQuery(book), fields = "items(volumeInfo(description))") as? ApiResponse.Success)
            ?.data?.items?.firstOrNull()?.volumeInfo?.description
            ?.htmlToPlainText()?.takeIf { it.isNotBlank() }
    }

    private fun titleAndAuthorQuery(book: Book): String = buildString {
        append("intitle:\"${book.title.replace("\"", "")}\"")
        book.authors.firstOrNull()?.let { append(" inauthor:\"${it.replace("\"", "")}\"") }
    }

    /**
     * Whether Google Play sells [book] where the reader is. Google's results
     * include sequels, workbooks and translations, so only the same title by
     * the same author counts; [preferredLanguage] ("en") settles which of
     * several. Null when Google can't be asked.
     */
    suspend fun getStoreInfo(book: Book, preferredLanguage: String? = null): StoreInfo? {
        val google = googleBooks?.takeIf { it.isEnabled } ?: return null
        val cacheKey = "store:${book.workKey}:${book.title}:${book.authorLine}"
        cached<StoreInfo>(cacheKey)?.let { return it }
        val volumes = (google.searchForSale(titleAndAuthorQuery(book)) as? ApiResponse.Success)?.data?.items ?: return null

        val offers = volumes.filter { it.isSameBook(book) }.mapNotNull { volume ->
            volume.toOffer()?.let { volume.volumeInfo?.language to it }
        }
        val offer = offers.firstOrNull { (language, _) -> language == preferredLanguage } ?: offers.firstOrNull()
        val info = StoreInfo(country = volumes.firstNotNullOfOrNull { it.saleInfo?.country }, ebook = offer?.second)
        store(cacheKey, info)
        return info
    }

    private fun GoogleVolume.toOffer(): EbookOffer? {
        val volumeId = id ?: return null
        val amount = saleInfo?.retailPrice?.amount
        val currency = saleInfo?.retailPrice?.currencyCode
        return when {
            saleInfo?.saleability == "FREE" -> EbookOffer(volumeId, price = null)
            saleInfo?.saleability == "FOR_SALE" && amount != null && currency != null ->
                EbookOffer(volumeId, EbookOffer.Price(amount, currency))
            else -> null
        }
    }

    /** Authors match on surname, since "J. K. Rowling" and "Joanne Rowling" are both in use. */
    private fun GoogleVolume.isSameBook(book: Book): Boolean {
        val title = book.title.exactKey()
        if (title.isEmpty() || volumeInfo?.title?.exactKey() != title) return false
        val surnames = book.authors.map { it.surnameKey() }.filter { it.isNotEmpty() }
        return volumeInfo.authors.orEmpty().any { it.surnameKey() in surnames }
    }

    /**
     * Names the book behind an ISBN Open Library doesn't know, through Google
     * Books. Null when Google doesn't know it either, the lookup fails, or no
     * API key is configured; callers then fall back to asking the reader.
     */
    suspend fun findTitleForIsbn(isbn: String): TitleHint? {
        val google = googleBooks?.takeIf { it.isEnabled } ?: return null
        val cacheKey = "isbn-title:$isbn"
        cached<TitleHint>(cacheKey)?.let { return it }

        // Only the title and authors come back; nothing else about the book is needed
        val info = (google.search("isbn:$isbn", fields = "items(volumeInfo(title,authors))") as? ApiResponse.Success)
            ?.data?.items?.firstOrNull()?.volumeInfo
        val title = info?.title?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val hint = TitleHint(title = title, authors = info.authors.orEmpty().filter { it.isNotBlank() })
        store(cacheKey, hint)
        return hint
    }

    /**
     * The work's series and position, read from its first page of editions,
     * which is where Open Library records series. Null when editions don't
     * agree or give no number, which is common.
     */
    suspend fun getSeries(workKey: String): SeriesLabel? {
        val key = workKey.toBareKey()
        if (!key.isOpenLibraryKey) return null
        val cacheKey = "series:$key"
        cached<SeriesHolder>(cacheKey)?.let { return it.label }
        val editions = (apis.getEditions(key, offset = 0, limit = EDITIONS_PAGE_SIZE) as? ApiResponse.Success)
            ?.data?.entries?.map { it.toEdition() }
            ?: return null
        val label = SeriesLabel.fromEditions(editions)
        // Cached even when absent, so a book with no series isn't asked about again
        store(cacheKey, SeriesHolder(label))
        return label
    }

    private data class SeriesHolder(val label: SeriesLabel?)

    /**
     * Every edition of a work, fetched page by page. Popular works have hundreds,
     * so this stops at [MAX_EDITIONS]; a later page failing keeps what arrived.
     */
    suspend fun getEditions(workKey: String): ApiResponse<List<Edition>> {
        val key = workKey.toBareKey()
        // Google Books lists each edition as its own volume, and a book typed in has only the one
        if (!key.isOpenLibraryKey) return ApiResponse.Success(emptyList())
        val cacheKey = "editions:$key"
        cached<List<Edition>>(cacheKey)?.let { return ApiResponse.Success(it) }

        val editions = mutableListOf<Edition>()
        var offset = 0
        while (offset < MAX_EDITIONS) {
            val response = apis.getEditions(key, offset = offset, limit = EDITIONS_PAGE_SIZE)
            val page = (response as? ApiResponse.Success)?.data
            if (page == null) {
                if (editions.isEmpty()) {
                    @Suppress("UNCHECKED_CAST")
                    return response as ApiResponse<List<Edition>>
                }
                break
            }
            editions += page.entries.map { it.toEdition() }
            offset += page.entries.size
            if (page.entries.isEmpty() || offset >= page.size) break
        }
        val distinct = editions.distinctBy { it.key }
        store(cacheKey, distinct)
        return ApiResponse.Success(distinct)
    }

    /**
     * Follows merge redirects, which is how Open Library retires duplicate works.
     * A work can be merged more than once, so a short chain is followed; one that
     * never lands on a real work is treated as missing.
     */
    private suspend fun resolveWork(workKey: String): ApiResponse<WorkResponse> {
        var key = workKey
        repeat(MAX_REDIRECTS + 1) {
            val response = apis.getWork(key)
            val work = (response as? ApiResponse.Success)?.data ?: return response
            val target = work.location?.toBareKey()
            if (!work.isRedirect || target == null || target == key) return response
            key = target
        }
        return ApiResponse.Failure.Exception(NoSuchElementException("Too many redirects from /works/$workKey"))
    }

    private suspend inline fun <reified T> cached(key: String): T? = cacheMutex.withLock {
        val entry = cache[key] ?: return@withLock null
        if (clock.now().toEpochMilliseconds() - entry.storedAtMillis > CACHE_TTL_MILLIS) {
            cache.remove(key)
            null
        } else {
            entry.value as? T
        }
    }

    private suspend fun store(key: String, value: Any) = cacheMutex.withLock {
        cache[key] = Cached(value, clock.now().toEpochMilliseconds())
        while (cache.size > MAX_CACHE_ENTRIES) {
            cache.remove(cache.keys.first())
        }
    }
}

/** Letters and digits only, lowercased: "The  Goat-Days" and "the goat days" match. */
private fun String.matchKey(): String = lowercase().filter { it.isLetterOrDigit() }

/** Like [matchKey] but keeps vowel signs, which tell many Malayalam and Hindi words apart. */
private fun String.exactKey(): String = lowercase().filter {
    it.isLetterOrDigit() || it.category == CharCategory.NON_SPACING_MARK || it.category == CharCategory.COMBINING_SPACING_MARK
}

private fun String.surnameKey(): String = trim().substringAfterLast(' ').exactKey()

/** True for Malayalam, Devanagari and other non-Latin scripts, where Open Library is thin. */
private fun String.hasNonLatinLetters(): Boolean = any { it.isLetter() && it.code > 0x024F }
