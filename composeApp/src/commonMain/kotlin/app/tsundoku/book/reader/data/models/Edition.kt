package app.tsundoku.book.reader.data.models

/**
 * One printing of a work: a particular publisher, format, language and page
 * count. The reader picks theirs so page counts and covers match their copy.
 */
data class Edition(
    /** Edition id without the "/books/" prefix, e.g. "OL32848840M". */
    val key: String,
    val title: String? = null,
    val publisher: String? = null,
    val publicationYear: Int? = null,
    val pageCount: Int? = null,
    val isbn: String? = null,
    val coverId: Long? = null,
    /** Open Library's language code, e.g. "eng". */
    val languageCode: String? = null,
    /** As Open Library records it: "Paperback", "Hardcover", "Mass Market Paperback"... */
    val format: String? = null,
    /** Series this edition is listed under, as free text. */
    val series: List<String> = emptyList()
) {
    val languageName: String? get() = languageCode?.let { LANGUAGE_NAMES[it] ?: it.uppercase() }

    /** "Paperback · Hodder · 2006": what tells two editions apart at a glance. */
    val summary: String
        get() = listOfNotNull(format, publisher, publicationYear?.toString()).joinToString("  ·  ")

    companion object {
        /** The languages most of the catalogue is in; any other shows its code. */
        private val LANGUAGE_NAMES = mapOf(
            "eng" to "English", "spa" to "Spanish", "fre" to "French", "ger" to "German", "ita" to "Italian",
            "por" to "Portuguese", "dut" to "Dutch", "rus" to "Russian", "pol" to "Polish", "swe" to "Swedish",
            "dan" to "Danish", "nor" to "Norwegian", "fin" to "Finnish", "cze" to "Czech", "hun" to "Hungarian",
            "rum" to "Romanian", "gre" to "Greek", "tur" to "Turkish", "heb" to "Hebrew", "ara" to "Arabic",
            "per" to "Persian", "hin" to "Hindi", "ben" to "Bengali", "tam" to "Tamil", "mal" to "Malayalam",
            "tel" to "Telugu", "mar" to "Marathi", "urd" to "Urdu", "chi" to "Chinese", "jpn" to "Japanese",
            "kor" to "Korean", "vie" to "Vietnamese", "tha" to "Thai", "ind" to "Indonesian", "cat" to "Catalan",
            "ukr" to "Ukrainian", "bul" to "Bulgarian", "srp" to "Serbian", "hrv" to "Croatian", "lat" to "Latin",
            "nob" to "Norwegian", "nno" to "Norwegian", "ice" to "Icelandic", "est" to "Estonian", "lav" to "Latvian",
            "lit" to "Lithuanian", "slo" to "Slovak", "slv" to "Slovenian", "wel" to "Welsh", "gle" to "Irish",
            "afr" to "Afrikaans", "swa" to "Swahili", "tgl" to "Tagalog", "kan" to "Kannada", "guj" to "Gujarati",
            "pan" to "Punjabi", "mul" to "Several languages"
        )

        /** Device languages (ISO 639-1, "en") as Open Library writes them (MARC, "eng"). */
        private val FROM_DEVICE_LANGUAGE = mapOf(
            "en" to "eng", "es" to "spa", "fr" to "fre", "de" to "ger", "it" to "ita", "pt" to "por", "nl" to "dut",
            "ru" to "rus", "pl" to "pol", "sv" to "swe", "da" to "dan", "nb" to "nor", "no" to "nor", "fi" to "fin",
            "cs" to "cze", "hu" to "hun", "ro" to "rum", "el" to "gre", "tr" to "tur", "he" to "heb", "ar" to "ara",
            "fa" to "per", "hi" to "hin", "bn" to "ben", "ta" to "tam", "ml" to "mal", "te" to "tel", "mr" to "mar",
            "ur" to "urd", "zh" to "chi", "ja" to "jpn", "ko" to "kor", "vi" to "vie", "th" to "tha", "id" to "ind",
            "ca" to "cat", "uk" to "ukr", "kn" to "kan", "gu" to "guj", "pa" to "pan"
        )

        fun openLibraryLanguage(deviceLanguage: String): String? = FROM_DEVICE_LANGUAGE[deviceLanguage.lowercase()]
    }
}

/** The work as the reader's own edition shows it: its cover, ISBN, publisher and length. */
fun Book.withEdition(edition: Edition): Book = copy(
    coverId = edition.coverId ?: coverId,
    isbn = edition.isbn ?: isbn,
    publisher = edition.publisher ?: publisher,
    pageCount = edition.pageCount ?: pageCount,
    pageCountSource = if (edition.pageCount != null) DataSource.OPEN_LIBRARY else pageCountSource,
    editionKey = edition.key
)
