package app.tsundoku.book.reader

import io.ktor.client.engine.mock.respondError
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.HttpClient
import app.tsundoku.book.reader.data.local.cache.PageCache
import app.tsundoku.book.reader.data.remote.apis.RecommendApis
import app.tsundoku.book.reader.data.repo.RecommendationRepository
import com.russhwolf.settings.MapSettings
import app.tsundoku.book.reader.data.local.preference.AppPreference
import app.tsundoku.book.reader.data.models.ReadingStatus
import app.tsundoku.book.reader.data.remote.apis.OpenLibraryApis.SearchField
import app.tsundoku.book.reader.data.repo.BookRepository
import app.tsundoku.book.reader.data.repo.LibraryRepository
import app.tsundoku.book.reader.data.models.Subject
import app.tsundoku.book.reader.data.local.cover.CoverStorage
import app.tsundoku.book.reader.ui.addbook.AddBookViewModel
import app.tsundoku.book.reader.ui.addbook.CoverPhotoResult
import app.tsundoku.book.reader.ui.bookdetails.BookDetailsViewModel
import app.tsundoku.book.reader.ui.discover.DiscoverViewModel
import app.tsundoku.book.reader.ui.importer.ImportViewModel
import app.tsundoku.book.reader.ui.importer.TextFileResult
import app.tsundoku.book.reader.ui.library.LibraryFilter
import app.tsundoku.book.reader.ui.library.LibraryViewModel
import app.tsundoku.book.reader.ui.scanner.ScanResult
import app.tsundoku.book.reader.ui.search.SearchViewModel
import app.tsundoku.book.reader.ui.tracker.ReadingTrackerViewModel
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val server = FakeOpenLibrary(dispatcher)
    private val prefs = AppPreference(MapSettings())
    private lateinit var library: LibraryRepository

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        library = LibraryRepository(testDatabase(), TestClock(), dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun searchViewModel() = SearchViewModel(BookRepository(server.apis), library, prefs)

    @Test
    fun a_book_typed_in_needs_a_title_and_valid_numbers() = runTest(dispatcher) {
        val viewModel = AddBookViewModel(AddBookViewModel.Prefill(), library)
        viewModel.update { copy(pageCount = "lots", isbn = "123") }
        viewModel.save()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.triedToSave)
        assertNotNull(state.titleError)
        assertNotNull(state.pageError)
        assertNotNull(state.isbnError)
        assertNull(state.savedKey)
        assertTrue(library.observeLibrary().first().isEmpty())
    }

    @Test
    fun a_book_typed_in_is_saved_to_the_chosen_shelf_and_opens_offline() = runTest(dispatcher) {
        val viewModel = AddBookViewModel(AddBookViewModel.Prefill(title = " Balyakalasakhi "), library)
        viewModel.update {
            copy(authors = "Vaikom Muhammad Basheer, ", pageCount = "82", year = "1944", isbn = "978-81-264-3809-9", status = ReadingStatus.FINISHED)
        }
        viewModel.save()
        advanceUntilIdle()

        val key = assertNotNull(viewModel.uiState.value.savedKey)
        assertTrue(key.startsWith("MB_"))
        val entry = assertNotNull(library.getEntry(key))
        assertEquals("Balyakalasakhi", entry.book.title)
        assertEquals(listOf("Vaikom Muhammad Basheer"), entry.book.authors)
        assertEquals(82, entry.book.pageCount)
        assertEquals(1944, entry.book.publicationYear)
        assertEquals("9788126438099", entry.book.isbn)
        assertEquals(ReadingStatus.FINISHED, entry.status)

        // Its page comes from the library alone: Open Library is never asked
        val details = BookDetailsViewModel(key, BookRepository(server.apis), library, recommendations())
        advanceUntilIdle()
        assertEquals("Balyakalasakhi", details.uiState.value.book?.title)
        assertNull(details.uiState.value.error)
        assertFalse(details.uiState.value.isShowingSavedCopy)
        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun a_book_typed_in_can_be_corrected_and_its_page_shows_the_change() = runTest(dispatcher) {
        val adding = AddBookViewModel(AddBookViewModel.Prefill(title = "Balyakalasakhy"), library)
        adding.update { copy(publisher = "DC Books", pageCount = "82") }
        adding.save()
        advanceUntilIdle()
        val key = assertNotNull(adding.uiState.value.savedKey)
        val details = BookDetailsViewModel(key, BookRepository(server.apis), library, recommendations())
        advanceUntilIdle()

        val editing = AddBookViewModel(AddBookViewModel.Prefill(editKey = key), library)
        advanceUntilIdle()
        // The form opens with what was saved
        assertEquals("Balyakalasakhy", editing.uiState.value.title)
        assertEquals("82", editing.uiState.value.pageCount)
        editing.update { copy(title = "Balyakalasakhi", publisher = "") }
        editing.save()
        advanceUntilIdle()

        assertEquals(key, editing.uiState.value.savedKey)
        val book = assertNotNull(library.getEntry(key)).book
        assertEquals("Balyakalasakhi", book.title)
        // Blanked on purpose, so cleared rather than kept
        assertNull(book.publisher)
        assertEquals(82, book.pageCount)
        assertEquals(1, library.observeLibrary().first().size)
        assertEquals("Balyakalasakhi", details.uiState.value.book?.title)
    }

    /** Remembers covers in memory instead of on disk. */
    private class FakeCoverStorage : CoverStorage {
        val saved = mutableMapOf<String, ByteArray>()
        override fun save(workKey: String, jpeg: ByteArray, nowMillis: Long): String =
            "localcover:$workKey-$nowMillis.jpg".also { saved[it] = jpeg }
        override fun delete(coverUrl: String) { saved.remove(coverUrl) }
        override fun read(coverUrl: String) = saved[coverUrl]
        override fun restore(coverUrl: String, jpeg: ByteArray) { saved[coverUrl] = jpeg }
    }

    @Test
    fun a_chosen_cover_photo_is_saved_replaced_and_removed_with_the_book() = runTest(dispatcher) {
        val covers = FakeCoverStorage()
        val adding = AddBookViewModel(AddBookViewModel.Prefill(title = "Ente Katha"), library, covers, TestClock(), dispatcher)
        adding.onCoverPicked(CoverPhotoResult.Picked(byteArrayOf(1, 2, 3)))
        adding.save()
        advanceUntilIdle()
        val key = assertNotNull(adding.uiState.value.savedKey)
        val first = assertNotNull(library.getEntry(key)).book.coverUrl
        assertEquals(listOf(first), covers.saved.keys.toList())

        // Replacing it leaves only the new photo
        val clock = TestClock().apply { advanceDays(1) }
        val replacing = AddBookViewModel(AddBookViewModel.Prefill(editKey = key), library, covers, clock, dispatcher)
        advanceUntilIdle()
        assertEquals(first, replacing.uiState.value.coverUrl)
        replacing.onCoverPicked(CoverPhotoResult.Picked(byteArrayOf(4)))
        replacing.save()
        advanceUntilIdle()
        val second = assertNotNull(library.getEntry(key)).book.coverUrl
        assertTrue(second != first)
        assertEquals(listOf(second), covers.saved.keys.toList())

        // Removing it clears the book's cover and deletes the file
        val removing = AddBookViewModel(AddBookViewModel.Prefill(editKey = key), library, covers, clock, dispatcher)
        advanceUntilIdle()
        removing.removeCover()
        removing.save()
        advanceUntilIdle()
        assertNull(assertNotNull(library.getEntry(key)).book.coverUrl)
        assertTrue(covers.saved.isEmpty())
    }

    @Test
    fun leaving_the_form_asks_only_when_something_would_be_lost() = runTest(dispatcher) {
        // Opened from a search: the prefilled title isn't the reader's own work yet
        val adding = AddBookViewModel(AddBookViewModel.Prefill(title = "Ente Katha"), library, FakeCoverStorage(), TestClock(), dispatcher)
        assertFalse(adding.uiState.value.hasUnsavedChanges)
        adding.update { copy(authors = "Basheer") }
        assertTrue(adding.uiState.value.hasUnsavedChanges)
        adding.update { copy(authors = "") }
        assertFalse(adding.uiState.value.hasUnsavedChanges)
        adding.onCoverPicked(CoverPhotoResult.Picked(byteArrayOf(1)))
        assertTrue(adding.uiState.value.hasUnsavedChanges)
        adding.update { copy(authors = "Basheer") }
        adding.save()
        advanceUntilIdle()
        // Saved: nothing left to lose on the way out
        assertFalse(adding.uiState.value.hasUnsavedChanges)
    }

    @Test
    fun search_waits_for_typing_to_settle_and_sends_one_request() = runTest(dispatcher) {
        server.on("/search.json", FakeOpenLibrary.SEARCH_DUNE_PAGE_1)
        val viewModel = searchViewModel()

        viewModel.onQueryChanged("d")
        viewModel.onQueryChanged("du")
        advanceTimeBy(200)
        viewModel.onQueryChanged("dun")
        viewModel.onQueryChanged("dune")
        advanceTimeBy(300)
        assertEquals(0, server.requestsTo("/search.json"))

        advanceUntilIdle()
        assertEquals(1, server.requestsTo("/search.json"))
        assertEquals("dune", server.requests.single().parameters["q"])
        assertEquals(2, viewModel.uiState.value.results.size)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun too_short_queries_and_partial_isbns_send_nothing() = runTest(dispatcher) {
        val viewModel = searchViewModel()

        viewModel.onQueryChanged("d")
        advanceUntilIdle()
        viewModel.onFieldChanged(SearchField.ISBN)
        viewModel.onQueryChanged("978-0441")
        advanceUntilIdle()

        assertTrue(server.requests.isEmpty())
        assertFalse(viewModel.uiState.value.hasSearched)
    }

    @Test
    fun isbn_input_is_normalised_before_searching() = runTest(dispatcher) {
        server.on("/search.json", FakeOpenLibrary.SEARCH_DUNE_PAGE_1)
        val viewModel = searchViewModel()

        viewModel.onFieldChanged(SearchField.ISBN)
        viewModel.onQueryChanged("978-0-441-17271-9")
        advanceUntilIdle()

        assertEquals("9780441172719", server.requests.single().parameters["isbn"])
    }

    @Test
    fun search_errors_and_empty_results_are_distinguished() = runTest(dispatcher) {
        val viewModel = searchViewModel()
        viewModel.onQueryChanged("dune")
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.error)

        server.on("/search.json", """{"numFound":0,"docs":[]}""")
        viewModel.retry()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.error)
        assertTrue(viewModel.uiState.value.isEmptyResult)
    }

    private fun searchPage(start: Int, total: Int = 100) = """{"numFound":$total,"docs":[""" +
        (start until start + 20).joinToString(",") { """{"key":"/works/OL${it}W","title":"Book $it"}""" } + "]}"

    @Test
    fun typing_while_the_next_page_loads_does_not_stop_paging() = runTest(dispatcher) {
        server.on("/search.json", searchPage(1))
        val viewModel = searchViewModel()
        viewModel.onQueryChanged("dune")
        advanceUntilIdle()

        server.responseDelayMillis = 1_000
        viewModel.loadMore()
        runCurrent()
        assertTrue(viewModel.uiState.value.isLoadingMore)

        viewModel.onQueryChanged("hobbit")
        server.responseDelayMillis = 0
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLoadingMore)

        server.on("/search.json", searchPage(21))
        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(40, viewModel.uiState.value.results.size)
    }

    @Test
    fun switching_subject_while_a_page_loads_does_not_stop_paging() = runTest(dispatcher) {
        val subjectPage = """{"work_count":100,"works":[""" +
            (1..20).joinToString(",") { """{"key":"/works/OL${it}W","title":"Book $it"}""" } + "]}"
        Subject.featured.forEach { server.on("/subjects/${it.slug}.json", subjectPage) }
        val viewModel = DiscoverViewModel(BookRepository(server.apis))
        advanceUntilIdle()

        server.responseDelayMillis = 1_000
        viewModel.loadMoreSubject()
        runCurrent()
        assertTrue(viewModel.uiState.value.isLoadingMoreSubject)

        viewModel.onSubjectSelected(Subject.featured[1])
        server.responseDelayMillis = 0
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isLoadingMoreSubject)
    }

    @Test
    fun recent_searches_follow_changes_made_elsewhere_and_skip_partial_queries() = runTest(dispatcher) {
        server.on("/search.json", FakeOpenLibrary.SEARCH_DUNE_PAGE_1)
        val viewModel = searchViewModel()
        viewModel.onQueryChanged("d")
        viewModel.onSubmit()
        viewModel.onQueryChanged("dune")
        viewModel.onSubmit()
        advanceUntilIdle()
        assertEquals(listOf("dune"), viewModel.uiState.value.recentSearches)

        // Cleared from Settings, which has its own ViewModel
        prefs.clearRecentSearches()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.recentSearches.isEmpty())
    }

    @Test
    fun a_scanned_isbn_with_one_match_opens_the_book() = runTest(dispatcher) {
        server.on("/search.json", """{"numFound":1,"docs":[{"key":"/works/OL893414W","title":"Dune"}]}""")
        val viewModel = searchViewModel()

        viewModel.startScan()
        assertTrue(viewModel.uiState.value.isScanning)
        viewModel.onScanResult(ScanResult.Scanned("9780441172719"))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isScanning)
        assertEquals(SearchField.ISBN, state.field)
        assertEquals("9780441172719", server.requests.single().parameters["isbn"])
        assertEquals("OL893414W", state.openWorkKey)
        // Scanned codes aren't typed searches, so they stay out of Recent
        assertTrue(state.recentSearches.isEmpty())
    }

    @Test
    fun a_scanned_isbn_with_several_matches_just_shows_them() = runTest(dispatcher) {
        server.on("/search.json", FakeOpenLibrary.SEARCH_DUNE_PAGE_1)
        val viewModel = searchViewModel()
        viewModel.onScanResult(ScanResult.Scanned("9780441172719"))
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.openWorkKey)
        assertEquals(2, viewModel.uiState.value.results.size)
    }

    @Test
    fun an_unknown_isbn_offers_a_title_search() = runTest(dispatcher) {
        server.on("/search.json", """{"numFound":0,"docs":[]}""")
        val viewModel = searchViewModel()
        viewModel.onScanResult(ScanResult.Scanned("9780143464525"))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isEmptyResult)

        viewModel.searchByTitleInstead()
        val state = viewModel.uiState.value
        assertEquals(SearchField.TITLE, state.field)
        assertEquals("", state.query)
        assertFalse(state.hasSearched)
        assertEquals(1, state.focusRequest)
    }

    @Test
    fun an_isbn_open_library_lacks_is_found_by_title_through_google_books() = runTest(dispatcher) {
        val viewModel = SearchViewModel(BookRepository(server.apis, googleBooks = server.googleBooks), library, prefs)
        server.on("/books/v1/volumes", """{"items":[{"volumeInfo":{"title":"Never Lie","authors":["Freida McFadden"]}}]}""")
        server.on("/search.json", "isbn", "9780143464525", """{"numFound":0,"docs":[]}""")
        server.on("/search.json", "q", "Never Lie Freida McFadden", """{"numFound":3,"docs":[
            {"key":"/works/OL34224558W","title":"Never Lie","author_name":["Freida McFadden"]},
            {"key":"/works/OL44558905W","title":"Never Lie / Ward D / Locked Door","author_name":["Freida McFadden"]},
            {"key":"/works/OL1W","title":"Study Guide","author_name":["SuperSummary"]}]}""")
        viewModel.onScanResult(ScanResult.Scanned("9780143464525"))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("9780143464525", state.titleFallback?.isbn)
        assertEquals("Never Lie", state.titleFallback?.hint?.title)
        assertEquals("Never Lie Freida McFadden", server.requests.last { it.encodedPath == "/search.json" }.parameters["q"])
        // Of three matches, the exact title by the same author opens
        assertEquals("OL34224558W", state.openWorkKey)
        // The ISBN is what Google is asked first; the title search after it may ask again for books Open Library lacks
        assertEquals("isbn:9780143464525", server.requests.first { it.encodedPath == "/books/v1/volumes" }.parameters["q"])
    }

    @Test
    fun a_barcode_that_is_not_an_isbn_searches_nothing() = runTest(dispatcher) {
        val viewModel = searchViewModel()
        viewModel.onScanResult(ScanResult.Scanned("5000159407236"))
        advanceUntilIdle()

        assertTrue(server.requests.isEmpty())
        assertNotNull(viewModel.uiState.value.scanMessage)
        assertEquals("", viewModel.uiState.value.query)
    }

    @Test
    fun import_matches_by_isbn_then_title_and_saves_the_chosen_books() = runTest(dispatcher) {
        library.add(testBook(key = "OL3W", title = "Emma"), ReadingStatus.FINISHED)
        server.on("/search.json", "isbn", "9780765311788", """{"numFound":1,"docs":[{"key":"/works/OL1W","title":"The Final Empire","author_name":["Brandon Sanderson"]}]}""")
        server.on("/search.json", "q", "Dune Frank Herbert", """{"numFound":2,"docs":[
            {"key":"/works/OL9W","title":"Dune Messiah","author_name":["Frank Herbert"]},
            {"key":"/works/OL2W","title":"Dune","author_name":["Frank Herbert"]}]}""")
        server.on("/search.json", "q", "Emma Jane Austen", """{"numFound":1,"docs":[{"key":"/works/OL3W","title":"Emma","author_name":["Jane Austen"]}]}""")
        server.on("/search.json", "q", "Unknown Book Nobody", """{"numFound":0,"docs":[]}""")
        val csv = """
            Title,Authors,ISBN/UID,Read Status,Date Added,Last Date Read,Star Rating,Moods,Pace,Owned?
            The Final Empire,Brandon Sanderson,9780765311788,read,2024/01/01,2024/02/01,5,,,No
            Dune,Frank Herbert,,to-read,2024/01/01,,,,,No
            Emma,Jane Austen,,read,2024/01/01,2024/01/09,,,,No
            Unknown Book,Nobody,,to-read,2024/01/01,,,,,No
        """.trimIndent()
        val viewModel = ImportViewModel(BookRepository(server.apis), library)

        viewModel.onFilePicked(TextFileResult.Picked(csv))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(ImportViewModel.Phase.REVIEW, state.phase)
        val byTitle = state.rows.associateBy { it.book.title }
        assertEquals("OL1W", byTitle.getValue("The Final Empire").match?.workKey)
        // Title search skips "Dune Messiah" for the exact "Dune"
        assertEquals("OL2W", byTitle.getValue("Dune").match?.workKey)
        assertEquals(ImportViewModel.MatchState.IN_LIBRARY, byTitle.getValue("Emma").state)
        assertEquals(ImportViewModel.MatchState.NOT_FOUND, byTitle.getValue("Unknown Book").state)
        assertEquals(2, state.selectedCount)

        viewModel.importSelected()
        advanceUntilIdle()
        assertEquals(ImportViewModel.Phase.DONE, viewModel.uiState.value.phase)
        assertEquals(2, viewModel.uiState.value.importedCount)
        assertEquals(ReadingStatus.FINISHED, library.getEntry("OL1W")?.status)
        assertEquals(5.0, library.getEntry("OL1W")?.rating)
        assertEquals(ReadingStatus.WANT_TO_READ, library.getEntry("OL2W")?.status)
    }

    @Test
    fun an_unreachable_open_library_is_not_mistaken_for_a_missing_book() = runTest(dispatcher) {
        server.on("/search.json", "{}", HttpStatusCode.ServiceUnavailable)
        val viewModel = ImportViewModel(BookRepository(server.apis), library)
        viewModel.onFilePicked(TextFileResult.Picked("Title,Authors,Read Status\nDune,Frank Herbert,to-read"))
        advanceUntilIdle()
        assertEquals(ImportViewModel.MatchState.FAILED, viewModel.uiState.value.rows.single().state)

        server.on("/search.json", """{"numFound":1,"docs":[{"key":"/works/OL2W","title":"Dune","author_name":["Frank Herbert"]}]}""")
        viewModel.retryFailed()
        advanceUntilIdle()
        assertEquals(ImportViewModel.MatchState.FOUND, viewModel.uiState.value.rows.single().state)
    }

    @Test
    fun the_same_book_twice_in_an_export_imports_once() = runTest(dispatcher) {
        server.on("/search.json", """{"numFound":1,"docs":[{"key":"/works/OL2W","title":"Dune","author_name":["Frank Herbert"]}]}""")
        val viewModel = ImportViewModel(BookRepository(server.apis), library)
        viewModel.onFilePicked(TextFileResult.Picked("Title,Authors,Read Status\nDune,Frank Herbert,read\nDune,Frank Herbert,to-read"))
        advanceUntilIdle()

        val states = viewModel.uiState.value.rows.sortedBy { it.id }.map { it.state }
        assertEquals(listOf(ImportViewModel.MatchState.FOUND, ImportViewModel.MatchState.DUPLICATE), states)
        assertEquals(1, viewModel.uiState.value.selectedCount)
    }

    @Test
    fun a_file_that_is_not_an_export_says_so() = runTest(dispatcher) {
        val viewModel = ImportViewModel(BookRepository(server.apis), library)
        viewModel.onFilePicked(TextFileResult.Picked("name,amount\nrent,1200"))
        assertEquals(ImportViewModel.Phase.CHOOSE_FILE, viewModel.uiState.value.phase)
        assertNotNull(viewModel.uiState.value.message)
    }

    @Test
    fun library_filters_and_sorts_saved_books() = runTest(dispatcher) {
        library.add(testBook(key = "OL1W", title = "Persuasion"), ReadingStatus.FINISHED)
        library.add(testBook(key = "OL2W", title = "Emma"), ReadingStatus.READING)
        library.add(testBook(key = "OL3W", title = "The Hobbit"), ReadingStatus.READING)
        val viewModel = LibraryViewModel(LibraryFilter.All, library, prefs)
        advanceUntilIdle()

        assertEquals(3, viewModel.uiState.value.entries.size)

        viewModel.onFilterSelected(LibraryFilter.Shelf(ReadingStatus.READING))
        viewModel.onSortSelected(LibraryViewModel.SortOrder.TITLE)
        assertEquals(listOf("Emma", "The Hobbit"), viewModel.uiState.value.entries.map { it.book.title })
        assertEquals(1, viewModel.uiState.value.countFor(LibraryFilter.Shelf(ReadingStatus.FINISHED)))

        viewModel.setStatus("OL2W", ReadingStatus.ON_HOLD)
        advanceUntilIdle()
        assertEquals(listOf("The Hobbit"), viewModel.uiState.value.entries.map { it.book.title })
    }

    @Test
    fun tracker_rejects_invalid_pages_and_saves_valid_ones() = runTest(dispatcher) {
        library.add(testBook(pages = 400), ReadingStatus.READING)
        val viewModel = ReadingTrackerViewModel("OL893414W", library, prefs)
        advanceUntilIdle()

        viewModel.onPageInputChanged("401")
        viewModel.saveProgress()
        assertEquals("This edition has 400 pages", viewModel.uiState.value.pageError)

        viewModel.onPageInputChanged("100")
        assertEquals(25, viewModel.uiState.value.previewPercent)
        viewModel.saveProgress()
        advanceUntilIdle()

        assertEquals(100, viewModel.uiState.value.entry?.currentPage)
        assertEquals(1, viewModel.uiState.value.history.size)
    }

    @Test
    fun tracker_page_field_follows_mark_as_finished() = runTest(dispatcher) {
        library.add(testBook(pages = 400), ReadingStatus.READING)
        val viewModel = ReadingTrackerViewModel("OL893414W", library, prefs)
        advanceUntilIdle()

        viewModel.onPageInputChanged("600")
        viewModel.saveProgress()
        viewModel.markFinished()
        advanceUntilIdle()

        assertEquals("400", viewModel.uiState.value.pageInput)
        assertNull(viewModel.uiState.value.pageError)
    }

    @Test
    fun details_of_a_merged_work_follow_the_saved_book() = runTest(dispatcher) {
        server.on("/works/OL893415W.json", FakeOpenLibrary.WORK_REDIRECT)
        server.on("/works/OL893414W.json", FakeOpenLibrary.WORK_DUNE)
        val viewModel = BookDetailsViewModel("OL893415W", BookRepository(server.apis), library, recommendations())
        advanceUntilIdle()

        viewModel.addToLibrary(ReadingStatus.READING)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isInLibrary)

        viewModel.setRating(4.0)
        advanceUntilIdle()
        assertEquals(4.0, library.getEntry("OL893414W")?.rating)
    }

    @Test
    fun details_suggest_more_books_from_the_first_genre() = runTest(dispatcher) {
        server.on("/works/OL893414W.json", FakeOpenLibrary.WORK_DUNE)
        val works = (1..6).joinToString(",") { """{"key":"/works/OL${it}W","title":"Book $it"}""" }
        server.on("/subjects/science_fiction.json", """{"work_count":6,"works":[{"key":"/works/OL893414W","title":"Dune"},$works]}""")
        val viewModel = BookDetailsViewModel("OL893414W", BookRepository(server.apis), library, recommendations())
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Science fiction", state.similarGenre)
        assertEquals(6, state.similarBooks.size)
        assertTrue(state.similarBooks.none { it.workKey == "OL893414W" })
    }

    @Test
    fun details_fall_back_to_the_saved_copy_when_offline() = runTest(dispatcher) {
        library.add(testBook().copy(description = "Saved description"), ReadingStatus.READING)
        val viewModel = BookDetailsViewModel("OL893414W", BookRepository(server.apis), library, recommendations())
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("Saved description", state.book?.description)
        assertTrue(state.isShowingSavedCopy)
        assertNull(state.error)
        assertTrue(state.isInLibrary)
    }

    @Test
    fun details_add_to_library_from_the_remote_record() = runTest(dispatcher) {
        server.on("/works/OL893414W.json", FakeOpenLibrary.WORK_DUNE)
        server.on("/search.json", FakeOpenLibrary.SEARCH_DUNE_BY_KEY)
        server.on("/books/OL32848840M.json", FakeOpenLibrary.EDITION_DUNE)
        val viewModel = BookDetailsViewModel("OL893414W", BookRepository(server.apis), library, recommendations())
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isInLibrary)

        viewModel.addToLibrary(ReadingStatus.WANT_TO_READ)
        advanceUntilIdle()

        assertEquals(ReadingStatus.WANT_TO_READ, viewModel.uiState.value.entry?.status)
        assertEquals("Hodder", library.getCachedBook("OL893414W")?.publisher)
    }

    /** The AI proxy isn't configured in these tests, as in a build without its key. */
    private fun recommendations() = RecommendationRepository(
        apis = RecommendApis(HttpClient(MockEngine { respondError(HttpStatusCode.NotFound) }), baseUrl = "", token = ""),
        bookRepository = BookRepository(server.apis),
        pageCache = PageCache(testDatabase(), FakeOpenLibrary.testJson),
        json = FakeOpenLibrary.testJson
    )
}
