package app.tsundoku.book.reader.data.local.cover

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.posix.memcpy
import platform.Foundation.writeToFile

actual object CoverFiles {

    actual fun directory(): String {
        val documents = NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).first() as String
        return "$documents/covers"
    }

    @OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
    actual fun write(name: String, bytes: ByteArray) {
        val dir = directory()
        NSFileManager.defaultManager.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
        val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
        data.writeToFile("$dir/$name", atomically = true)
    }

    @OptIn(ExperimentalForeignApi::class)
    actual fun read(name: String): ByteArray? {
        val data = NSData.dataWithContentsOfFile("${directory()}/$name") ?: return null
        val size = data.length.toInt()
        if (size == 0) return ByteArray(0)
        return ByteArray(size).apply { usePinned { memcpy(it.addressOf(0), data.bytes, data.length) } }
    }

    @OptIn(ExperimentalForeignApi::class)
    actual fun delete(name: String) {
        NSFileManager.defaultManager.removeItemAtPath("${directory()}/$name", error = null)
    }
}
