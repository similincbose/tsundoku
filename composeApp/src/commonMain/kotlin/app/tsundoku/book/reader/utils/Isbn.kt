package app.tsundoku.book.reader.utils

/**
 * Reads an ISBN out of a scanned barcode. A book's barcode is an EAN-13 that
 * starts with 978 or 979 (the "Bookland" prefixes); anything else, such as the
 * price add-on or a product code on a magazine, is not an ISBN.
 */
object Isbn {

    /** The ISBN in [raw] (13 digits, or 10 with a possible X), or null if it isn't one. */
    fun fromBarcode(raw: String): String? {
        val compact = raw.trim().uppercase().filter { it.isDigit() || it == 'X' }
        return when {
            compact.length == 13 && (compact.startsWith("978") || compact.startsWith("979")) &&
                isValid13(compact) -> compact
            compact.length == 10 && isValid10(compact) -> compact
            else -> null
        }
    }

    /** Weights alternate 1 and 3; the total including the check digit is a multiple of 10. */
    private fun isValid13(isbn: String): Boolean {
        if (!isbn.all { it.isDigit() }) return false
        val sum = isbn.mapIndexed { index, c -> (c - '0') * if (index % 2 == 0) 1 else 3 }.sum()
        return sum % 10 == 0
    }

    /** Weights 10 down to 1; X stands for 10 and only in the last place. */
    private fun isValid10(isbn: String): Boolean {
        if (!isbn.take(9).all { it.isDigit() }) return false
        val last = isbn.last()
        if (!last.isDigit() && last != 'X') return false
        val sum = isbn.mapIndexed { index, c ->
            val value = if (c == 'X') 10 else c - '0'
            value * (10 - index)
        }.sum()
        return sum % 11 == 0
    }
}
