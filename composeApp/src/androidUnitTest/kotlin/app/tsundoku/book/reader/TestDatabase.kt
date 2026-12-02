package app.tsundoku.book.reader

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.tsundoku.book.reader.data.models.Book
import app.tsundoku.book.reader.database.BookTrackerDatabase
import kotlin.time.Clock
import kotlin.time.Instant

/** A fresh in-memory database with the real schema, for each test. */
fun testDatabase(): BookTrackerDatabase {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    BookTrackerDatabase.Schema.create(driver)
    return BookTrackerDatabase(driver)
}

/** A clock the test moves by hand, so date-dependent behaviour is deterministic. */
class TestClock(var current: Instant = Instant.fromEpochMilliseconds(1_764_000_000_000)) : Clock {
    override fun now(): Instant = current

    fun advanceDays(days: Int) {
        current = Instant.fromEpochMilliseconds(current.toEpochMilliseconds() + days * 86_400_000L)
    }
}

fun testBook(key: String = "OL893414W", title: String = "Dune", pages: Int? = 412) = Book(
    workKey = key,
    title = title,
    authors = listOf("Frank Herbert"),
    coverId = 11481354,
    pageCount = pages,
    subjects = listOf("Science fiction")
)

/**
 * The schema as version 1 shipped it, for migration tests. Written out rather
 * than derived, so later schema changes can't quietly change what is migrated.
 */
fun version1Driver(): JdbcSqliteDriver {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    listOf(
        """CREATE TABLE book (work_key TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, authors TEXT NOT NULL,
            cover_id INTEGER, description TEXT, isbn TEXT, publisher TEXT, publication_year INTEGER,
            page_count INTEGER, subjects TEXT NOT NULL, edition_key TEXT, cached_at INTEGER NOT NULL)""",
        """CREATE TABLE user_book (work_key TEXT NOT NULL PRIMARY KEY REFERENCES book(work_key), status TEXT NOT NULL,
            date_added INTEGER NOT NULL, date_started INTEGER, date_finished INTEGER,
            current_page INTEGER NOT NULL DEFAULT 0, total_pages INTEGER, rating INTEGER, notes TEXT,
            last_updated INTEGER NOT NULL)""",
        "CREATE INDEX user_book_status_index ON user_book(status)",
        """CREATE VIEW library_entry AS SELECT user_book.*, book.title FROM user_book
            JOIN book ON book.work_key = user_book.work_key""",
        """CREATE TABLE reading_progress (id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
            work_key TEXT NOT NULL REFERENCES user_book(work_key), page INTEGER NOT NULL,
            recorded_at INTEGER NOT NULL, note TEXT)"""
    ).forEach { driver.execute(null, it, 0) }
    return driver
}
