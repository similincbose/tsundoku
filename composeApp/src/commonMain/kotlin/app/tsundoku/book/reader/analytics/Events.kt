package app.tsundoku.book.reader.analytics

import kotlin.jvm.JvmInline

/**
 * Every event the app logs. Firebase's limits: names up to 40 characters of
 * letters, digits and underscores, 25 parameters each, 500 names in all.
 * A parameter shows in Firebase's reports only once it's registered there as a
 * custom dimension or metric (50 of each), so reuse names before adding new ones.
 */
object Events {
    // Getting around
    const val SCREEN_VIEW = "screen_view"
    const val TAB_SELECTED = "tab_selected"
    const val SHELF_LINK_OPENED = "shelf_link_opened"
    const val BOOK_OPENED = "book_opened"
    const val BOOK_VIEWED = "book_viewed"
    const val LINK_OPENED = "link_opened"
    const val LOAD_FAILED = "load_failed"
    const val RETRY_TAPPED = "retry_tapped"
    const val TRACKER_OPENED = "tracker_opened"
    const val READING_SWIPED = "reading_swiped"
    const val DIALOG_SHOWN = "dialog_shown"
    const val DIALOG_DISMISSED = "dialog_dismissed"

    // Trouble behind the scenes: what to look at first when something is reported broken
    const val REQUEST_FAILED = "request_failed"
    const val REQUEST_SLOW = "request_slow"
    const val SAVED_DATA_UNREADABLE = "saved_data_unreadable"
    const val SAVED_LIST_SHOWN = "saved_list_shown"
    const val LINK_FAILED = "link_failed"

    // Finding books
    const val SEARCH_PERFORMED = "search_performed"
    const val SEARCH_FIELD_CHANGED = "search_field_changed"
    const val SEARCH_SUGGESTION_USED = "search_suggestion_used"
    const val SEARCH_MORE_LOADED = "search_more_loaded"
    const val SEARCH_CLEARED = "search_cleared"
    const val SEARCH_BY_TITLE_USED = "search_by_title_used"
    const val SEARCH_HISTORY_CLEARED = "search_history_cleared"
    const val SCAN_STARTED = "scan_started"
    const val SCAN_FINISHED = "scan_finished"
    const val TRENDING_PERIOD_SELECTED = "trending_period_selected"
    const val SUBJECT_SELECTED = "subject_selected"
    const val SUBJECT_MORE_LOADED = "subject_more_loaded"
    const val PICK_RANDOM_USED = "pick_random_used"
    const val FOR_YOU_LOADED = "for_you_loaded"
    const val FOR_YOU_REFRESHED = "for_you_refreshed"

    // The book page
    const val COVER_ENLARGED = "cover_enlarged"
    const val DESCRIPTION_EXPANDED = "description_expanded"
    const val COPY_SHEET_OPENED = "copy_sheet_opened"
    const val BUY_LINK_OPENED = "buy_link_opened"

    // The reader's library
    const val BOOK_ADDED = "book_added"
    const val BOOK_REMOVED = "book_removed"
    const val SHELF_CHANGED = "shelf_changed"
    const val RATING_SET = "rating_set"
    const val RATING_CLEARED = "rating_cleared"
    const val NOTES_SAVED = "notes_saved"
    const val TAG_CHANGED = "tag_changed"
    const val MOOD_CHANGED = "mood_changed"
    const val PACE_CHANGED = "pace_changed"
    const val WARNING_CHANGED = "warning_changed"
    const val FORMAT_CHANGED = "format_changed"
    const val OWNED_CHANGED = "owned_changed"
    const val FAVORITE_CHANGED = "favorite_changed"
    const val UP_NEXT_CHANGED = "up_next_changed"
    const val MOOD_SUGGESTION = "mood_suggestion"
    const val EDITIONS_LOADED = "editions_loaded"
    const val EDITION_CHOSEN = "edition_chosen"
    const val EDITION_LANGUAGE_SELECTED = "edition_language_selected"
    const val MANUAL_BOOK_STARTED = "manual_book_started"
    const val MANUAL_BOOK_SAVED = "manual_book_saved"
    const val MANUAL_BOOK_REJECTED = "manual_book_rejected"
    const val MANUAL_BOOK_DISCARDED = "manual_book_discarded"
    const val COVER_PHOTO_PICKED = "cover_photo_picked"
    const val COVER_PHOTO_REMOVED = "cover_photo_removed"

    // Reading
    const val PROGRESS_SAVED = "progress_saved"
    const val PROGRESS_REJECTED = "progress_rejected"
    const val LENGTH_REJECTED = "length_rejected"
    const val LENGTH_CHANGED = "length_changed"
    const val GOALS_SAVED = "goals_saved"

    // Looking back
    const val LIBRARY_FILTER_SELECTED = "library_filter_selected"
    const val LIBRARY_SORT_SELECTED = "library_sort_selected"
    const val LIBRARY_LAYOUT_CHANGED = "library_layout_changed"
    const val JOURNAL_FILTER_CHANGED = "journal_filter_changed"
    const val STATS_YEAR_SELECTED = "stats_year_selected"
    const val STATS_CHART_CHANGED = "stats_chart_changed"

    // Data and settings
    const val IMPORT_FILE_PICKED = "import_file_picked"
    const val IMPORT_MATCHED = "import_matched"
    const val IMPORT_RETRIED = "import_retried"
    const val IMPORT_SELECT_ALL = "import_select_all"
    const val IMPORT_ABANDONED = "import_abandoned"
    const val IMPORT_COMPLETED = "import_completed"
    const val LIBRARY_EXPORTED = "library_exported"
    const val LIBRARY_CLEARED = "library_cleared"
    const val DRIVE_BACKUP = "drive_backup"
    const val DRIVE_RESTORE = "drive_restore"
    const val SETTING_CHANGED = "setting_changed"
}

/** The name of one detail sent with an event. Its own type, so a name typed out as text doesn't compile. */
@JvmInline
value class Param(val key: String)

/** Every detail an event can carry. Reuse one before adding another: Firebase reports on 50 at most. */
object Params {
    val ACTION = Param("action")
    val AGAIN = Param("again")
    val AMOUNT = Param("amount")
    val BOOKS_GOAL = Param("books_goal")
    val BOOK_ID = Param("book_id")
    val BOOK_SOURCE = Param("book_source")
    val BOOK_TITLE = Param("book_title")
    val CHOICES = Param("choices")
    val CODE = Param("code")
    val COUNT = Param("count")
    val CURRENCY = Param("currency")
    val DIALOG = Param("dialog")
    val DURATION_MS = Param("duration_ms")
    val EDITION_ID = Param("edition_id")
    val ENABLED = Param("enabled")
    val ENDPOINT = Param("endpoint")
    val ERROR = Param("error")
    val FIELD = Param("field")
    val FIELDS = Param("fields")
    val FILTER = Param("filter")
    val FORMAT = Param("format")
    val FOUND = Param("found")
    val FROM = Param("from")
    val HAS_AUTHOR = Param("has_author")
    val HAS_COVER = Param("has_cover")
    val HAS_DESCRIPTION = Param("has_description")
    val HAS_ISBN = Param("has_isbn")
    val HAS_NOTE = Param("has_note")
    val HAS_PAGES = Param("has_pages")
    val HAS_SAVED_COPY = Param("has_saved_copy")
    val HAS_TITLE = Param("has_title")
    val IN_LIBRARY = Param("in_library")
    val ISBN_BY_TITLE = Param("isbn_by_title")
    val IS_NEW = Param("is_new")
    val LANGUAGE = Param("language")
    val LAYOUT = Param("layout")
    val LENGTH = Param("length")
    val LINK = Param("link")
    val LINK_TYPE = Param("link_type")
    val METHOD = Param("method")
    val MOOD = Param("mood")
    val NOTES_ONLY = Param("notes_only")
    val OFFERED = Param("offered")
    val OFFLINE_COPY = Param("offline_copy")
    val OFFSET = Param("offset")
    val PACE = Param("pace")
    val PAGE = Param("page")
    val PAGES_GOAL = Param("pages_goal")
    val PERCENT = Param("percent")
    val PERIOD = Param("period")
    val PHASE = Param("phase")
    val POSITION = Param("position")
    val PRICE = Param("price")
    val RATING = Param("rating")
    val REASON = Param("reason")
    val RESULT = Param("result")
    val SCREEN_CLASS = Param("screen_class")
    val SCREEN_NAME = Param("screen_name")
    val SERVICE = Param("service")
    val SETTING = Param("setting")
    val SHEET = Param("sheet")
    val SHELF = Param("shelf")
    val SORT = Param("sort")
    val SOURCE = Param("source")
    val STATUS = Param("status")
    val STORE = Param("store")
    val SUBJECT = Param("subject")
    val TAB = Param("tab")
    val TO = Param("to")
    val TRIGGER = Param("trigger")
    val TYPE = Param("type")
    val UNIT = Param("unit")
    val VALUE = Param("value")
    val YEAR = Param("year")

    /** How many imported books ended up in one match [state]. */
    fun matched(state: String) = Param("matched_${state.lowercase()}")
}

/** Where something was done from, for [Params.SOURCE]; and where a book's data is from, for [Params.BOOK_SOURCE]. */
object Sources {
    const val BACKUP = "backup"
    const val BARCODE = "barcode"
    const val BOOK = "book"
    const val BOOK_PAGE = "book_page"
    const val COVER_PHOTO = "cover_photo"
    const val CRASH = "crash"
    const val DAILY = "daily"
    const val DISCOVER_SUBJECT = "discover_subject"
    const val DISCOVER_TRENDING = "discover_trending"
    const val DRIVE_SIGN_IN = "drive_sign_in"
    const val EDITIONS = "editions"
    const val EXPORT = "export"
    const val FOR_YOU_CACHE = "for_you_cache"
    const val GOOGLE_BOOKS = "google_books"
    const val HISTORY = "history"
    const val HOME = "home"
    const val HOME_FOR_YOU = "home_for_you"
    const val HOME_PICK = "home_pick"
    const val HOME_READING = "home_reading"
    const val HOME_RECENTLY_ADDED = "home_recently_added"
    const val HOME_RECENTLY_FINISHED = "home_recently_finished"
    const val HOME_UP_NEXT = "home_up_next"
    const val HOME_WANT_TO_READ = "home_want_to_read"
    const val IMPORT_FILE = "import_file"
    const val JOURNAL = "journal"
    const val LIBRARY = "library"
    const val LINK = "link"
    const val MANUAL = "manual"
    const val MORE_LIKE_THIS = "more_like_this"
    const val NETWORK = "network"
    const val OPEN_LIBRARY = "open_library"
    const val PAGE_CACHE = "page_cache"
    const val SCAN = "scan"
    const val SEARCH = "search"
    const val SEARCH_MORE = "search_more"
    const val SETTINGS = "settings"
    const val START_UP = "start_up"
    const val TRACKER = "tracker"
    const val TYPED_IN = "typed_in"
}

/** How something ended, for [Params.RESULT]. */
object Results {
    const val CANCELLED = "cancelled"
    const val DONE = "done"
    const val DRIVE_ERROR = "drive_error"
    const val EMPTY = "empty"
    const val FAILED = "failed"
    const val FOUND = "found"
    const val FULL = "full"
    const val ISBN = "isbn"
    const val NO_BACKUP = "no_backup"
    const val NO_CONSENT = "no_consent"
    const val NOT_AN_ISBN = "not_an_isbn"
    const val OFFLINE = "offline"
    const val OK = "ok"
    const val PICKED = "picked"
    const val READY = "ready"
    const val SAVED = "saved"
    const val SIGN_IN_CANCELLED = "sign_in_cancelled"
    const val SIGN_IN_UNAVAILABLE = "sign_in_unavailable"
    const val UNAVAILABLE = "unavailable"
    const val UNKNOWN_FORMAT = "unknown_format"
    const val UNREACHABLE = "unreachable"
    const val UNREADABLE = "unreadable"
}

/** What was done to a tag, mood, warning or suggestion, for [Params.ACTION]. */
object Actions {
    const val ACCEPTED = "accepted"
    const val ADDED = "added"
    const val DISMISSED = "dismissed"
    const val NONE = "none"
    const val REMOVED = "removed"
    const val REQUESTED = "requested"
    const val SHOWN = "shown"
}

/** The dialogs, menus and sheets a reader can open and back out of, for [Params.DIALOG]. */
object Dialogs {
    const val CLEAR_LIBRARY = "clear_library"
    const val DISCARD_BOOK = "discard_book"
    const val GOALS = "goals"
    const val NOTES = "notes"
    const val PICK = "pick"
    const val REMOVE_BOOK = "remove_book"
    const val SHELF = "shelf"
    const val SORT = "sort"
}

/** Facts attached to a crash report, beside every [UserProperties] value: where the reader was. */
object CrashKeys {
    const val SCREEN = "screen"
    /** The last book page opened; "manual" for a book the reader typed in. */
    const val BOOK = "book"
}

/** The reader's set-up, attached to every event. Firebase allows 25, with values up to 36 characters. */
object UserProperties {
    const val THEME = "theme"
    const val LIBRARY_LAYOUT = "library_layout"
    const val LIBRARY_SIZE = "library_size"
    const val DRIVE_AUTO_BACKUP = "drive_auto_backup"
    const val PROGRESS_NOTES = "progress_notes"
    /** "debug", "benchmark" or "release", so test builds can be filtered out of reports. */
    const val BUILD = "build"

    /** A range rather than a count, so readers fall into a few comparable groups. */
    fun librarySize(books: Int): String = when {
        books == 0 -> "0"
        books < 10 -> "1-9"
        books < 50 -> "10-49"
        books < 200 -> "50-199"
        else -> "200+"
    }
}
