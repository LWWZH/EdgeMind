package com.lwwzh.edgemind.core.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.lwwzh.edgemind.R
import com.lwwzh.edgemind.core.localizedForAppLocales
import com.lwwzh.edgemind.core.localizedString
import com.lwwzh.edgemind.core.model.AttachmentKind
import com.lwwzh.edgemind.core.model.AttachmentRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

data class AttachmentImportResult(
    val imported: List<AttachmentRef>,
    val errors: List<String>,
)

/**
 * Copies user-picked files into app-private attachment storage and classifies
 * them. Text-like files also get a truncated text extraction for prompt
 * injection; everything else is stored for display/opening only.
 */
class AttachmentRepository(context: Context) {

    private val appContext: Context = context.applicationContext

    val attachmentsDir: File by lazy {
        File(appContext.filesDir, DIR_NAME).apply { mkdirs() }
    }

    suspend fun importUris(uris: List<Uri>, maxTotal: Int): AttachmentImportResult =
        withContext(Dispatchers.IO) {
            val imported = mutableListOf<AttachmentRef>()
            val errors = mutableListOf<String>()
            for (uri in uris) {
                if (imported.size >= maxTotal) {
                    errors += appContext.localizedForAppLocales.resources.getQuantityString(R.plurals.error_attachment_limit, maxTotal, maxTotal)
                    break
                }
                try {
                    imported += importOne(uri)
                } catch (e: Exception) {
                    errors += (e.message ?: appContext.localizedString(R.string.error_could_not_import_a_file))
                }
            }
            AttachmentImportResult(imported, errors)
        }

    private fun importOne(uri: Uri): AttachmentRef {
        val displayName = queryDisplayName(uri)?.substringAfterLast('/')
            ?.ifBlank { null } ?: "attachment"
        val sizeFromProvider = querySize(uri)
        val extension = displayName.substringAfterLast('.', "").lowercase()
        val mimeType = appContext.contentResolver.getType(uri)
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)
            ?: "application/octet-stream"
        val kind = classify(mimeType, extension)

        val id = UUID.randomUUID().toString()
        val storedName = "$id-${sanitize(displayName)}"
        val target = File(attachmentsDir, storedName)

        var copied = 0L
        appContext.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    copied += read
                    if (copied > MAX_FILE_BYTES) {
                        output.flush()
                        target.delete()
                        throw IOException(
                            appContext.localizedString(
                                R.string.error_file_too_large,
                                displayName,
                                MAX_FILE_BYTES / (1024 * 1024),
                            )
                        )
                    }
                    output.write(buffer, 0, read)
                }
            }
        } ?: throw IOException(appContext.localizedString(R.string.error_could_not_open_file, displayName))

        val extractedText = if (kind == AttachmentKind.TEXT) {
            extractText(target)
        } else {
            null
        }

        return AttachmentRef(
            id = id,
            fileName = displayName,
            mimeType = mimeType,
            kind = kind,
            path = target.absolutePath,
            sizeBytes = if (sizeFromProvider > 0) sizeFromProvider else copied,
            extractedText = extractedText,
        )
    }

    private fun extractText(file: File): String? {
        val bytes = file.inputStream().use { input ->
            val buffer = ByteArray(MAX_EXTRACT_BYTES)
            var offset = 0
            while (offset < buffer.size) {
                val read = input.read(buffer, offset, buffer.size - offset)
                if (read < 0) break
                offset += read
            }
            buffer.copyOf(offset)
        }
        val decoded = bytes.toString(Charsets.UTF_8).replace("\u0000", "")
        if (decoded.length <= MAX_EXTRACTED_CHARS) return decoded
        return decoded.substring(0, MAX_EXTRACTED_CHARS) + "\n[... truncated ...]"
    }

    fun delete(attachment: AttachmentRef) {
        runCatching { File(attachment.path).delete() }
    }

    /**
     * Writes a generated image (interleaved RGB from the SD engine) into
     * attachment storage as a PNG and returns its reference, ready to attach
     * to a chat message. The display name is sanitised like imported files.
     */
    suspend fun saveGeneratedImage(
        rgb: ByteArray,
        width: Int,
        height: Int,
        displayName: String,
    ): AttachmentRef = withContext(Dispatchers.IO) {
        require(width > 0 && height > 0 && rgb.size == width * height * 3) {
            appContext.localizedString(R.string.error_generated_image_dimensions)
        }
        val bitmap = rgbToBitmap(rgb, width, height)
        try {
            val id = UUID.randomUUID().toString()
            val safeName = sanitize(displayName).ifBlank { "generated.png" }
            val target = File(attachmentsDir, "$id-$safeName")
            target.outputStream().use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    appContext.localizedString(R.string.error_could_not_encode_png)
                }
            }
            AttachmentRef(
                id = id,
                fileName = safeName,
                mimeType = "image/png",
                kind = AttachmentKind.IMAGE,
                path = target.absolutePath,
                sizeBytes = target.length(),
                extractedText = null,
            )
        } finally {
            bitmap.recycle()
        }
    }

    private fun classify(mimeType: String, extension: String): AttachmentKind = when {
        mimeType.startsWith("image/") -> AttachmentKind.IMAGE
        mimeType.startsWith("video/") -> AttachmentKind.VIDEO
        mimeType.startsWith("audio/") -> AttachmentKind.AUDIO
        mimeType.startsWith("text/") ||
            mimeType == "application/json" ||
            mimeType == "application/xml" ||
            extension in TEXT_EXTENSIONS -> AttachmentKind.TEXT
        else -> AttachmentKind.FILE
    }

    private fun sanitize(name: String): String =
        name.map { if (it.isLetterOrDigit() || it == '.' || it == '-' || it == '_') it else '_' }
            .joinToString("")
            .ifBlank { "file" }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
    }.getOrNull()

    private fun querySize(uri: Uri): Long = runCatching {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0) cursor.getLong(idx) else -1L
                } else -1L
            } ?: -1L
    }.getOrDefault(-1L)

    companion object {
        private const val DIR_NAME = "attachments"
        const val MAX_ATTACHMENTS_PER_MESSAGE = 5
        private const val MAX_FILE_BYTES = 25L * 1024 * 1024
        private const val MAX_EXTRACT_BYTES = 256 * 1024
        const val MAX_EXTRACTED_CHARS = 8_000

        private val TEXT_EXTENSIONS = setOf(
            "txt", "md", "markdown", "log", "csv", "json", "xml", "html", "htm",
            "kt", "kts", "java", "py", "js", "ts", "c", "cpp", "h", "cs", "go",
            "rs", "swift", "sh", "yaml", "yml", "toml", "ini", "sql",
        )
    }
}

/** Converts interleaved RGB bytes (3 per pixel, row-major) to a [Bitmap]. */
fun rgbToBitmap(rgb: ByteArray, width: Int, height: Int): Bitmap {
    val pixels = IntArray(width * height)
    for (i in pixels.indices) {
        val r = rgb[i * 3].toInt() and 0xFF
        val g = rgb[i * 3 + 1].toInt() and 0xFF
        val b = rgb[i * 3 + 2].toInt() and 0xFF
        pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
}
