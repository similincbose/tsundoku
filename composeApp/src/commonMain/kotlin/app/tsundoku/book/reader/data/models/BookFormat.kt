package app.tsundoku.book.reader.data.models

/**
 * How the reader has the book. Print and ebook progress is counted in pages;
 * audiobook progress in minutes, so the same bookmark columns hold minutes for
 * an audiobook and Open Library's page count doesn't apply to it.
 */
enum class BookFormat(val label: String) {
    PRINT("Print"),
    EBOOK("Ebook"),
    AUDIOBOOK("Audiobook");

    val isAudio: Boolean get() = this == AUDIOBOOK

    companion object {
        fun fromName(name: String?): BookFormat = entries.firstOrNull { it.name == name } ?: PRINT

        /** StoryGraph's Format column: "audio", "digital", "paperback", "hardcover"... */
        fun fromExport(text: String?): BookFormat {
            val value = text?.lowercase() ?: return PRINT
            return when {
                "audio" in value -> AUDIOBOOK
                "digital" in value || "ebook" in value || "kindle" in value -> EBOOK
                else -> PRINT
            }
        }
    }
}

/** Common content warnings offered as suggestions; the reader can type any other. */
object ContentWarnings {
    const val MAX_LENGTH = 40

    val suggestions = listOf(
        "Violence", "Death", "Grief", "Sexual content", "Abuse", "Domestic abuse",
        "Self-harm", "Suicide", "Mental illness", "Drug use", "Alcoholism",
        "Racism", "Homophobia", "Animal death", "Child death", "Cancer",
        "Pregnancy loss", "Murder", "War", "Torture"
    )

    /** StoryGraph lists them as "Graphic: Violence, Death; Moderate: Grief". */
    fun fromExport(text: String?): List<String> =
        text.orEmpty().split(',', ';', '\n')
            .map { it.substringAfter(':').trim().take(MAX_LENGTH) }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
}
