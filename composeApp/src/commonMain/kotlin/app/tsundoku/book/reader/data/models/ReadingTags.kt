package app.tsundoku.book.reader.data.models

/**
 * How a book felt to read, tagged by the reader. Several can apply to one
 * book; statistics count them across everything finished.
 */
enum class Mood(val label: String) {
    ADVENTUROUS("Adventurous"),
    CHALLENGING("Challenging"),
    DARK("Dark"),
    EMOTIONAL("Emotional"),
    FUNNY("Funny"),
    HOPEFUL("Hopeful"),
    INFORMATIVE("Informative"),
    INSPIRING("Inspiring"),
    LIGHTHEARTED("Lighthearted"),
    MYSTERIOUS("Mysterious"),
    REFLECTIVE("Reflective"),
    RELAXING("Relaxing"),
    SAD("Sad"),
    TENSE("Tense");

    companion object {
        fun fromName(name: String): Mood? = entries.firstOrNull { it.name == name }

        /** The listed mood a reader's own words name, by label or name, ignoring case. */
        fun matching(text: String): Mood? = text.trim().let { t ->
            entries.firstOrNull { it.label.equals(t, ignoreCase = true) || it.name.equals(t, ignoreCase = true) }
        }
    }
}

/** How quickly a book moved, as the reader felt it. One per book. */
enum class Pace(val label: String) {
    SLOW("Slow"),
    MEDIUM("Medium"),
    FAST("Fast");

    companion object {
        fun fromName(name: String?): Pace? = entries.firstOrNull { it.name == name }
    }
}
