package app.tsundoku.book.reader.analytics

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

    // Finding books
    const val SEARCH_PERFORMED = "search_performed"
    const val SEARCH_FIELD_CHANGED = "search_field_changed"
    const val SEARCH_SUGGESTION_USED = "search_suggestion_used"
    const val SEARCH_MORE_LOADED = "search_more_loaded"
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
    const val EDITION_CHOSEN = "edition_chosen"
    const val EDITION_LANGUAGE_SELECTED = "edition_language_selected"
    const val MANUAL_BOOK_STARTED = "manual_book_started"
    const val MANUAL_BOOK_SAVED = "manual_book_saved"
    const val MANUAL_BOOK_REJECTED = "manual_book_rejected"
    const val COVER_PHOTO_PICKED = "cover_photo_picked"
    const val COVER_PHOTO_REMOVED = "cover_photo_removed"

    // Reading
    const val PROGRESS_SAVED = "progress_saved"
    const val PROGRESS_REJECTED = "progress_rejected"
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
    const val IMPORT_COMPLETED = "import_completed"
    const val LIBRARY_EXPORTED = "library_exported"
    const val LIBRARY_CLEARED = "library_cleared"
    const val DRIVE_BACKUP = "drive_backup"
    const val DRIVE_RESTORE = "drive_restore"
    const val SETTING_CHANGED = "setting_changed"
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
