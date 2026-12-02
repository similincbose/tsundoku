package app.tsundoku.book.reader

import app.tsundoku.book.reader.api.BookTrackerApi
import app.tsundoku.book.reader.data.models.Mood
import app.tsundoku.book.reader.data.models.Pace
import kotlin.test.Test
import kotlin.test.assertEquals

/** The server only returns names from the shared contract; they must match the app's own. */
class ApiContractTest {
    @Test
    fun mood_and_pace_names_match_the_server_contract() {
        assertEquals(Mood.entries.map { it.name }, BookTrackerApi.MOOD_NAMES)
        assertEquals(Pace.entries.map { it.name }, BookTrackerApi.PACE_NAMES)
    }
}
