package app.tsundoku.book.reader.utils

/**
 * Turns the light HTML some catalogues use in descriptions (<p>, <br>, <b>,
 * entities) into plain paragraphs, since the app shows text, not markup.
 */
fun String.htmlToPlainText(): String = this
    .replace(Regex("(?i)<br\\s*/?>"), "\n")
    .replace(Regex("(?i)</p>\\s*"), "\n\n")
    .replace(Regex("<[^>]+>"), "")
    .replace(Regex("&#(\\d+);")) { match -> match.groupValues[1].toIntOrNull()?.takeIf { it in 1..0xFFFF }?.let { Char(it).toString() } ?: "" }
    .replace("&nbsp;", " ")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace("&apos;", "'")
    .replace("&rsquo;", "’")
    .replace("&lsquo;", "‘")
    .replace("&rdquo;", "”")
    .replace("&ldquo;", "“")
    .replace("&mdash;", "—")
    .replace("&ndash;", "–")
    .replace("&hellip;", "…")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&amp;", "&")
    .replace(Regex("[ \\t]+\\n"), "\n")
    .replace(Regex("\\n{3,}"), "\n\n")
    .trim()
