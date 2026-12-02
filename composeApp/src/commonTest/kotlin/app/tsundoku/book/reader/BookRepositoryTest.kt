package app.tsundoku.book.reader

import com.skydoves.sandwich.ApiResponse
import app.tsundoku.book.reader.data.models.Book
import app.tsundoku.book.reader.data.models.DataSource
import app.tsundoku.book.reader.data.models.Edition
import app.tsundoku.book.reader.data.models.Genres
import app.tsundoku.book.reader.data.models.BookError
import app.tsundoku.book.reader.data.models.BookPage
import app.tsundoku.book.reader.data.models.cleanDescription
import app.tsundoku.book.reader.data.models.yearFrom
import app.tsundoku.book.reader.data.remote.apis.OpenLibraryApis.SearchField
import app.tsundoku.book.reader.data.repo.BookRepository
import app.tsundoku.book.reader.data.repo.BookRepository.TrendingPeriod
import app.tsundoku.book.reader.utils.ApiErrorMapper
import app.tsundoku.book.reader.utils.CoverUrls
import app.tsundoku.book.reader.utils.htmlToPlainText
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BookRepositoryTest {

    private val server = FakeOpenLibrary()
    private val repository = BookRepository(server.apis)

    @Test
    fun search_maps_docs_and_drops_untitled_ones() = runTest {
        server.on("/search.json", FakeOpenLibrary.SEARCH_DUNE_PAGE_1)

        val page = assertIs<ApiResponse.Success<BookPage>>(repository.search("dune", SearchField.ALL, 1)).data

        assertEquals(listOf("OL893414W", "OL893415W"), page.books.map { it.workKey })
        val dune = page.books.first()
        assertEquals("Dune", dune.title)
        assertEquals(listOf("Frank Herbert"), dune.authors)
        assertEquals(11481354L, dune.coverId)
        assertEquals(1965, dune.firstPublishYear)
        assertEquals("9780441172719", dune.isbn)
        assertEquals(3, page.totalCount)
    }

    @Test
    fun search_sends_the_field_specific_parameter_and_page() = runTest {
        server.on("/search.json", FakeOpenLibrary.SEARCH_DUNE_PAGE_1)

        repository.search("Frank Herbert", SearchField.AUTHOR, 2)

        val url = server.requests.single()
        assertEquals("Frank Herbert", url.parameters["author"])
        assertEquals("2", url.parameters["page"])
        assertEquals(BookRepository.PAGE_SIZE.toString(), url.parameters["limit"])
        assertNull(url.parameters["q"])
    }

    @Test
    fun repeated_search_is_served_from_cache() = runTest {
        server.on("/search.json", FakeOpenLibrary.SEARCH_DUNE_PAGE_1)

        repository.search("dune", SearchField.ALL, 1)
        repository.search(" Dune ", SearchField.ALL, 1)

        assertEquals(1, server.requestsTo("/search.json"))
    }

    @Test
    fun failures_are_not_cached() = runTest {
        server.on("/search.json", "{}", HttpStatusCode.ServiceUnavailable)
        val failure = assertIs<ApiResponse.Failure<*>>(repository.search("dune", SearchField.ALL, 1))
        assertEquals(BookError.SERVER, ApiErrorMapper.map(failure))

        server.on("/search.json", FakeOpenLibrary.SEARCH_DUNE_PAGE_1)
        assertIs<ApiResponse.Success<*>>(repository.search("dune", SearchField.ALL, 1))
        assertEquals(2, server.requestsTo("/search.json"))
    }

    @Test
    fun details_combine_work_search_entry_and_cover_edition() = runTest {
        server.on("/works/OL893414W.json", FakeOpenLibrary.WORK_DUNE)
        server.on("/search.json", FakeOpenLibrary.SEARCH_DUNE_BY_KEY)
        server.on("/books/OL32848840M.json", FakeOpenLibrary.EDITION_DUNE)

        val book = assertIs<ApiResponse.Success<Book>>(
            repository.getDetails("OL893414W")
        ).data

        assertEquals("Dune", book.title)
        assertEquals(listOf("Frank Herbert"), book.authors)
        assertEquals("Set on the desert planet Arrakis.", book.description)
        assertEquals(11481354L, book.coverId)
        assertEquals("Hodder", book.publisher)
        assertEquals("9781444738209", book.isbn)
        assertEquals(604, book.pageCount)
        assertEquals(1965, book.publicationYear)
        assertEquals(listOf("Science fiction", "Arrakis"), book.subjects)
        assertEquals("OL32848840M", book.editionKey)
        assertEquals(155, book.editionCount)
    }

    @Test
    fun details_follow_a_merged_work_redirect() = runTest {
        server.on("/works/OL893415W.json", FakeOpenLibrary.WORK_REDIRECT)
        server.on("/works/OL893414W.json", FakeOpenLibrary.WORK_DUNE)

        val book = assertIs<ApiResponse.Success<Book>>(
            repository.getDetails("OL893415W")
        ).data

        assertEquals("OL893414W", book.workKey)
        // No search entry or edition answered: the work alone still makes a book
        assertTrue(book.authors.isEmpty())
        assertNull(book.publisher)
    }

    @Test
    fun details_follow_a_chain_of_redirects_and_give_up_on_endless_ones() = runTest {
        server.on("/works/OL1W.json", """{"key":"/works/OL1W","type":{"key":"/type/redirect"},"location":"/works/OL893415W"}""")
        server.on("/works/OL893415W.json", FakeOpenLibrary.WORK_REDIRECT)
        server.on("/works/OL893414W.json", FakeOpenLibrary.WORK_DUNE)
        val book = assertIs<ApiResponse.Success<Book>>(repository.getDetails("OL1W")).data
        assertEquals("Dune", book.title)
        assertEquals("OL893414W", book.workKey)

        // Two works redirecting to each other never resolve
        server.on("/works/OL7W.json", """{"key":"/works/OL7W","type":{"key":"/type/redirect"},"location":"/works/OL8W"}""")
        server.on("/works/OL8W.json", """{"key":"/works/OL8W","type":{"key":"/type/redirect"},"location":"/works/OL7W"}""")
        val failure = assertIs<ApiResponse.Failure<*>>(repository.getDetails("OL7W"))
        assertEquals(BookError.NOT_FOUND, ApiErrorMapper.map(failure))
    }

    @Test
    fun duplicate_works_in_one_page_are_dropped() = runTest {
        server.on("/trending/daily.json", """{"works":[
            {"key":"/works/OL1W","title":"One"},{"key":"/works/OL1W","title":"One"},{"key":"/works/OL2W","title":"Two"}]}""")
        val page = (repository.getTrending(TrendingPeriod.DAILY) as ApiResponse.Success).data
        assertEquals(listOf("OL1W", "OL2W"), page.books.map { it.workKey })
    }

    /** Shapes from a real editions.json page: languages as key refs, pages sometimes absent. */
    @Test
    fun editions_map_language_format_and_year() = runTest {
        server.on("/works/OL893414W/editions.json", """{"size":2,"entries":[
            {"key":"/books/OL1M","title":"Dune","publishers":["Hodder"],"publish_date":"Jul 22, 2006","number_of_pages":604,
             "isbn_13":["9781444738209"],"covers":[123],"languages":[{"key":"/languages/eng"}],"physical_format":"paperback"},
            {"key":"/books/OL2M","title":"Ḥolit","publishers":["ʻAm-ʻoved"],"publish_date":"1989","languages":[{"key":"/languages/heb"}]}
        ]}""")

        val editions = assertIs<ApiResponse.Success<List<Edition>>>(repository.getEditions("OL893414W")).data
        assertEquals(2, editions.size)
        val hodder = editions.first()
        assertEquals("OL1M", hodder.key)
        assertEquals("Paperback  ·  Hodder  ·  2006", hodder.summary)
        assertEquals(604, hodder.pageCount)
        assertEquals("English", hodder.languageName)
        assertEquals("Hebrew", editions.last().languageName)
        assertNull(editions.last().pageCount)
    }

    @Test
    fun genre_slugs_match_open_library_subject_urls() {
        assertEquals("man-woman_relationships", Genres.slug("Man-woman relationships"))
        assertEquals("science_fiction", Genres.slug("Science  fiction"))
    }

    @Test
    fun google_books_fills_only_what_open_library_lacks() = runTest {
        val repository = BookRepository(server.apis, googleBooks = server.googleBooks)
        // Open Library: description but no page count, and the edition's ISBN
        server.on("/works/OL893414W.json", FakeOpenLibrary.WORK_DUNE)
        server.on("/search.json", """{"numFound":1,"docs":[{"key":"/works/OL893414W","title":"Dune","author_name":["Frank Herbert"],"isbn":["9780441172719"]}]}""")
        server.on("/books/v1/volumes", "q", "isbn:9780441172719", """{"items":[{"id":"PaWNEAAAQBAJ"}]}""")
        server.on("/books/v1/volumes/PaWNEAAAQBAJ", """{"id":"PaWNEAAAQBAJ","volumeInfo":{"pageCount":896,"printedPageCount":896,
            "description":"<p>NOW A MAJOR MOTION PICTURE</p>Google's text"}}""")

        // Details come back without waiting on Google; the gaps are filled as a second step
        val fromOpenLibrary = assertIs<ApiResponse.Success<Book>>(repository.getDetails("OL893414W")).data
        assertNull(fromOpenLibrary.pageCount)
        val book = repository.fillGaps(fromOpenLibrary)

        assertEquals(896, book.pageCount)
        assertEquals(DataSource.GOOGLE_BOOKS, book.pageCountSource)
        // Open Library's own description stays
        assertTrue(book.description!!.startsWith("Set on the desert planet Arrakis."))
        assertEquals(DataSource.OPEN_LIBRARY, book.descriptionSource)

        // Asked once: a second fill for the same book uses the remembered answer
        val googleCalls = server.requests.count { it.encodedPath.startsWith("/books/v1") }
        repository.fillGaps(fromOpenLibrary)
        assertEquals(googleCalls, server.requests.count { it.encodedPath.startsWith("/books/v1") })
    }

    @Test
    fun thin_open_library_search_adds_google_books_it_lacks() = runTest {
        val repository = BookRepository(server.apis, googleBooks = server.googleBooks)
        server.on("/search.json", """{"numFound":1,"docs":[{"key":"/works/OL1W","title":"Aadujeevitham","author_name":["Benyamin"]}]}""")
        server.on("/books/v1/volumes", """{"items":[
            {"id":"dup1","volumeInfo":{"title":"Aadu-jeevitham","authors":["Benyamin"]}},
            {"id":"AfgCMwEACAAJ","volumeInfo":{"title":"Bālyakālasakhi","authors":["Vaikkaṃ Muhammad Baṣīr"],"publishedDate":"1944-01",
                "industryIdentifiers":[{"type":"ISBN_10","identifier":"8126402331"}]}},
            {"id":"untitled","volumeInfo":{}}]}""")

        val page = assertIs<ApiResponse.Success<BookPage>>(repository.search("basheer", SearchField.ALL, 1)).data

        // Open Library's own result first; Google's copy of it and its untitled volume dropped
        assertEquals(listOf("OL1W", "GB_AfgCMwEACAAJ"), page.books.map { it.workKey })
        val google = page.books.last()
        assertEquals(1944, google.firstPublishYear)
        assertEquals("8126402331", google.isbn)
        // Google listed no cover, so none is asked for: it would send an "image not available" picture
        assertNull(google.coverUrl)
    }

    @Test
    fun google_books_volume_opens_as_a_book_without_editions() = runTest {
        val repository = BookRepository(server.apis, googleBooks = server.googleBooks)
        server.on("/books/v1/volumes/AfgCMwEACAAJ", """{"id":"AfgCMwEACAAJ","volumeInfo":{"title":"Bālyakālasakhi",
            "authors":["Vaikkaṃ Muhammad Baṣīr"],"pageCount":120,"description":"<p>A love story.</p>","categories":["Fiction"],
            "imageLinks":{"thumbnail":"http://books.google.com/books/content?id=AfgCMwEACAAJ&printsec=frontcover&img=1&zoom=1&edge=curl"}}}""")

        val book = assertIs<ApiResponse.Success<Book>>(repository.getDetails("GB_AfgCMwEACAAJ")).data
        assertEquals("Bālyakālasakhi", book.title)
        assertEquals(120, book.pageCount)
        assertEquals("A love story.", book.description)
        assertEquals(DataSource.GOOGLE_BOOKS, book.descriptionSource)
        // Over https, without the page-curl effect, and sized per screen
        assertEquals(
            "https://books.google.com/books/content?id=AfgCMwEACAAJ&printsec=frontcover&img=1&zoom=1&fife=w800",
            CoverUrls.of(book.coverId, book.isbn, CoverUrls.Size.LARGE, book.coverUrl)
        )
        assertEquals(emptyList(), (repository.getEditions(book.workKey) as ApiResponse.Success).data)
        assertNull(repository.getSeries(book.workKey))
        // Open Library is never asked about a Google Books volume
        assertTrue(server.requests.none { it.encodedPath.startsWith("/works") })
    }

    @Test
    fun without_a_key_google_books_is_never_called() = runTest {
        server.on("/works/OL893414W.json", FakeOpenLibrary.WORK_DUNE)
        val book = (repository.getDetails("OL893414W") as ApiResponse.Success).data
        repository.fillGaps(book)
        assertTrue(server.requests.none { it.encodedPath.startsWith("/books/v1") })
    }

    @Test
    fun catalogue_html_becomes_plain_paragraphs() {
        assertEquals(
            "It\u2019s here.\n\nPart two & more\nline",
            "<p>It&rsquo;s <b>here</b>.</p><p>Part two &amp; more<br/>line</p>".htmlToPlainText()
        )
    }

    @Test
    fun missing_work_maps_to_not_found() = runTest {
        val failure = assertIs<ApiResponse.Failure<*>>(repository.getDetails("OL1W"))
        assertEquals(BookError.NOT_FOUND, ApiErrorMapper.map(failure))
    }

    @Test
    fun trending_and_subject_listings_map_to_summaries() = runTest {
        server.on("/trending/weekly.json", FakeOpenLibrary.TRENDING)
        server.on("/subjects/fantasy.json", FakeOpenLibrary.SUBJECT_FANTASY)

        val trending = (repository.getTrending(TrendingPeriod.WEEKLY) as ApiResponse.Success).data
        assertEquals("Atomic Habits", trending.books.single().title)

        val subject = (repository.getSubject("fantasy", offset = 0) as ApiResponse.Success).data
        val alice = subject.books.single()
        assertEquals(listOf("Lewis Carroll"), alice.authors)
        assertEquals(10527843L, alice.coverId)
        assertTrue(subject.hasMore)
    }

    @Test
    fun description_cleanup_and_year_parsing() {
        assertEquals("Prose here.", "Prose here.\n----------\nSources".cleanDescription())
        assertEquals("See Dune for more", "See [Dune](https://x.org) for more".cleanDescription())
        assertEquals(2006, yearFrom("Jul 22, 2006"))
        assertEquals(1965, yearFrom("c1965"))
        assertNull(yearFrom("n.d."))
    }
}
