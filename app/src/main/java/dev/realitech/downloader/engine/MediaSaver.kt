package dev.realitech.downloader.engine

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import dev.realitech.downloader.core.Brand
import java.io.File

/** Moves a finished download to its final home: the shared gallery or the private folder. */
class MediaSaver(private val context: Context) {

    data class Saved(val location: String, val mime: String, val size: Long)

    fun save(file: File, private: Boolean): Saved {
        val mime = mimeOf(file.name)
        val size = file.length()
        return when {
            private -> Saved(moveTo(privateDir(), file).absolutePath, mime, size)
            Build.VERSION.SDK_INT >= 29 -> Saved(insertIntoMediaStore(file, mime).toString(), mime, size)
            else -> {
                val dir = File(Environment.getExternalStoragePublicDirectory(publicDir(mime)), Brand.FOLDER)
                val dest = moveTo(dir, file)
                MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(mime), null)
                Saved(dest.absolutePath, mime, size)
            }
        }
    }

    /** Uri another app can read, for opening or sharing. */
    fun shareableUri(location: String): Uri =
        if (location.startsWith("content://")) Uri.parse(location)
        else FileProvider.getUriForFile(context, "${context.packageName}.files", File(location))

    fun delete(location: String) {
        runCatching {
            if (location.startsWith("content://")) {
                context.contentResolver.delete(Uri.parse(location), null, null)
            } else {
                File(location).delete()
            }
        }
    }

    fun exists(location: String): Boolean = runCatching {
        if (location.startsWith("content://")) {
            context.contentResolver.openAssetFileDescriptor(Uri.parse(location), "r")?.use { true } ?: false
        } else File(location).exists()
    }.getOrDefault(false)

    private fun privateDir() = File(context.filesDir, "private")

    private fun insertIntoMediaStore(file: File, mime: String): Uri {
        val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
        val collection = when {
            mime.startsWith("video/") -> MediaStore.Video.Media.getContentUri(volume)
            mime.startsWith("audio/") -> MediaStore.Audio.Media.getContentUri(volume)
            mime.startsWith("image/") -> MediaStore.Images.Media.getContentUri(volume)
            else -> MediaStore.Downloads.getContentUri(volume)
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${publicDir(mime)}/${Brand.FOLDER}")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: error("MediaStore refused the file")
        try {
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out, 1 shl 16) } }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        file.delete()
        return uri
    }

    private fun publicDir(mime: String): String = when {
        mime.startsWith("video/") -> Environment.DIRECTORY_MOVIES
        mime.startsWith("audio/") -> Environment.DIRECTORY_MUSIC
        mime.startsWith("image/") -> Environment.DIRECTORY_PICTURES
        else -> Environment.DIRECTORY_DOWNLOADS
    }

    private fun moveTo(dir: File, file: File): File {
        dir.mkdirs()
        var dest = File(dir, file.name)
        var n = 1
        while (dest.exists()) dest = File(dir, "${file.nameWithoutExtension} (${n++}).${file.extension}")
        if (!file.renameTo(dest)) {
            file.copyTo(dest)
            file.delete()
        }
        return dest
    }

    private fun mimeOf(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: when (ext) {
            "mp4", "m4v", "mov" -> "video/mp4"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "ts" -> "video/mp2t"
            "m4a" -> "audio/mp4"
            "mp3" -> "audio/mpeg"
            "opus", "ogg" -> "audio/ogg"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "application/octet-stream"
        }
    }
}
