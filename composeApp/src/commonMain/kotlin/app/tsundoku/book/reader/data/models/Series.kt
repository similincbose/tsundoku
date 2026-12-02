package app.tsundoku.book.reader.data.models

/** A book's place in a series, e.g. "Mistborn" #1. */
data class SeriesLabel(val name: String, val position: Int) {
    val text: String get() = "$name #$position"

    companion object {
        /** Editions must agree this many times before a series is shown. */
        private const val MIN_VOTES = 2

        private val NUMBER_WORDS = mapOf(
            "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
            "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
            "i" to 1, "ii" to 2, "iii" to 3, "iv" to 4, "v" to 5,
            "vi" to 6, "vii" to 7, "viii" to 8, "ix" to 9, "x" to 10
        )

        // "Dune (1)", "Harry Potter, 1", "Harry Potter: Book One", "The Dune Chronicles, Book 1;",
        // "Mistborn -- [bk. 1]", "Harry Potter, I"
        private val WITH_NUMBER = Regex(
            // At least one separator before the number, so "Asterix" isn't read as "Aster" #9
            """^(.*?)[\s,;:.(\[#-]+(?:\b(?:book|bk|vol|volume|part|no|number)\b\.?)?\s*#?\s*""" +
                """(\d{1,3}|one|two|three|four|five|six|seven|eight|nine|ten|i{1,3}|iv|vi{0,3}|ix|x)[)\]]?[\s;.,]*$""",
            RegexOption.IGNORE_CASE
        )

        /**
         * Reads a series from what Open Library's editions record. The field is
         * free text in many shapes and languages and sometimes names a
         * publisher's imprint instead, so only English (or unlabelled) editions
         * count, spellings are merged, and nothing is shown unless several
         * editions agree on the series and one of them gives the book's number.
         */
        fun fromEditions(editions: List<Edition>): SeriesLabel? {
            val mentions = editions
                .filter { it.languageCode == null || it.languageCode == "eng" }
                .flatMap { edition -> edition.series.map(::parse) }
            if (mentions.isEmpty()) return null

            val byName = mentions.groupBy { normalise(it.first) }.filterKeys { it.isNotEmpty() }
            val (_, best) = byName.maxByOrNull { it.value.size } ?: return null
            if (best.size < MIN_VOTES) return null
            val position = best.mapNotNull { it.second }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
                ?: return null
            // Show the spelling most editions use, without a trailing " series" or " saga"
            val name = best.map { it.first }.groupingBy { it }.eachCount().maxBy { it.value }.key
                .replace(Regex("""(?i)\s+(series|saga)$"""), "")
            return SeriesLabel(name = name, position = position)
        }

        internal fun parse(raw: String): Pair<String, Int?> {
            val text = raw.trim().trimEnd(';', '.', ',').trim()
            val match = WITH_NUMBER.matchEntire(text) ?: return text to null
            val name = match.groupValues[1].trim().trimEnd(',', ';', ':', '(', '-', '[').trim()
            if (name.isEmpty()) return text to null
            val token = match.groupValues[2].lowercase()
            return name to (token.toIntOrNull() ?: NUMBER_WORDS[token])
        }

        /** "The Mistborn Saga", "Mistborn" and "mistborn" are the same series. */
        private fun normalise(name: String): String = name.lowercase()
            .removePrefix("the ")
            .replace(Regex("""\s+(series|saga|chronicles|trilogy|books)$"""), "")
            .replace(Regex("""[^a-z0-9 ]"""), "")
            .trim()
    }
}
