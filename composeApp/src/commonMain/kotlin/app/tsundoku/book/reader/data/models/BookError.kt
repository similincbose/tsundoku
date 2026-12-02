package app.tsundoku.book.reader.data.models

/** Everything that can go wrong talking to Open Library, worded for the reader. */
enum class BookError(val title: String, val message: String) {
    /** The phone can't reach the internet at all: no DNS, no route. */
    NETWORK(
        title = "You're offline",
        message = "Searching and discovering need a connection. Your library still works offline."
    ),
    /** Open Library is reachable but didn't answer in time; it happens, and usually passes. */
    SLOW(
        title = "Open Library is slow right now",
        message = "It took too long to answer. This usually passes in a moment, so try again."
    ),
    NOT_FOUND(
        title = "Book not found",
        message = "Open Library has no record for this book."
    ),
    RATE_LIMITED(
        title = "Too many requests",
        message = "Open Library asked us to slow down. Try again in a moment."
    ),
    SERVER(
        title = "Open Library is unavailable",
        message = "The catalogue is not responding right now. Try again shortly."
    ),
    UNKNOWN(
        title = "Something went wrong",
        message = "We couldn't load this. Try again."
    )
}
