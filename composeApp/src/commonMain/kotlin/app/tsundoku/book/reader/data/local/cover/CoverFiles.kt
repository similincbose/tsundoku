package app.tsundoku.book.reader.data.local.cover

/**
 * Cover photos the reader picked, kept as JPEGs in the app's own storage.
 * A book refers to one as "localcover:<file name>" rather than by full path,
 * because iOS moves an app's folder on updates; the path is worked out when
 * the cover is shown.
 */
expect object CoverFiles {
    /** Absolute path of the folder the photos live in. */
    fun directory(): String
    fun write(name: String, bytes: ByteArray)
    /** Null when the file is missing, as after a reinstall. */
    fun read(name: String): ByteArray?
    fun delete(name: String)
}

const val LOCAL_COVER_SCHEME = "localcover:"

fun String.isLocalCover(): Boolean = startsWith(LOCAL_COVER_SCHEME)

/** "localcover:MB_X-1.jpg" -> "file:///…/covers/MB_X-1.jpg", which the image loader reads. */
fun String.localCoverFileUrl(): String = "file://${CoverFiles.directory()}/${removePrefix(LOCAL_COVER_SCHEME)}"

/** Saves and removes picked cover photos; an interface so tests needn't touch the disk. */
interface CoverStorage {
    /** Stores [jpeg] for [workKey] and returns the value to keep as the book's cover. */
    fun save(workKey: String, jpeg: ByteArray, nowMillis: Long): String
    fun delete(coverUrl: String)
    /** The photo behind a "localcover:" value, for backups; null if missing or not a photo. */
    fun read(coverUrl: String): ByteArray?
    /** Puts a backed-up photo back under its original value, so the restored book finds it. */
    fun restore(coverUrl: String, jpeg: ByteArray)
}

object DeviceCoverStorage : CoverStorage {
    // The time in the name gives a replaced photo a new address, so no stale image is shown from cache
    override fun save(workKey: String, jpeg: ByteArray, nowMillis: Long): String {
        val name = "$workKey-$nowMillis.jpg"
        CoverFiles.write(name, jpeg)
        return LOCAL_COVER_SCHEME + name
    }

    override fun delete(coverUrl: String) {
        if (coverUrl.isLocalCover()) runCatching { CoverFiles.delete(coverUrl.removePrefix(LOCAL_COVER_SCHEME)) }
    }

    override fun read(coverUrl: String): ByteArray? =
        if (coverUrl.isLocalCover()) runCatching { CoverFiles.read(coverUrl.removePrefix(LOCAL_COVER_SCHEME)) }.getOrNull() else null

    override fun restore(coverUrl: String, jpeg: ByteArray) {
        val name = coverUrl.removePrefix(LOCAL_COVER_SCHEME)
        // A backup is outside data: only a plain file name may become a path
        if (coverUrl.isLocalCover() && name.isNotEmpty() && name.none { it == '/' || it == '\\' } && !name.startsWith(".")) {
            CoverFiles.write(name, jpeg)
        }
    }
}
