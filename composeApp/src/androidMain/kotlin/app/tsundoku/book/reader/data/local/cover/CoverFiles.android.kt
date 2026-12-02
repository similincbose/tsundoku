package app.tsundoku.book.reader.data.local.cover

import android.content.Context
import java.io.File

actual object CoverFiles {
    private lateinit var folder: File

    /** Called once from the Application, before any cover is shown. */
    fun init(context: Context) {
        folder = File(context.filesDir, "covers")
    }

    actual fun directory(): String = folder.absolutePath

    actual fun write(name: String, bytes: ByteArray) {
        folder.mkdirs()
        File(folder, name).writeBytes(bytes)
    }

    actual fun read(name: String): ByteArray? = File(folder, name).takeIf { it.isFile }?.readBytes()

    actual fun delete(name: String) {
        File(folder, name).delete()
    }
}
