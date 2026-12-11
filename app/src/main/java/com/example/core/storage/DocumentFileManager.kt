package com.example.core.storage

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

class DocumentFileManager(private val context: Context) {

    val documentsDir: File
        get() = File(context.filesDir, "Documents/SF PDF Tools").apply { mkdirs() }

    val exportsDir: File
        get() = File(context.filesDir, "exports").apply { mkdirs() }

    val signaturesDir: File
        get() = File(context.filesDir, "signatures").apply { mkdirs() }

    val vaultDir: File
        get() = File(context.filesDir, "vault").apply { mkdirs() }

    val tempDir: File
        get() = File(context.cacheDir, "sf_temp").apply { mkdirs() }

    fun sanitizeFileName(raw: String, fallbackPrefix: String = "Document"): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .trim()
            .take(80)
        return if (cleaned.isBlank()) {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            "${fallbackPrefix}_$stamp"
        } else {
            cleaned
        }
    }

    fun createUniqueFile(directory: File, desiredName: String, extension: String): File {
        directory.mkdirs()
        val extSuffix = ".$extension"
        val stripped = if (desiredName.endsWith(extSuffix, ignoreCase = true)) {
            desiredName.dropLast(extSuffix.length)
        } else {
            desiredName
        }
        val safeBase = sanitizeFileName(stripped)
        var candidate = File(directory, "$safeBase.$extension")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(directory, "${safeBase}_$counter.$extension")
            counter++
        }
        verifyInsideBaseDir(candidate, directory)
        return candidate
    }

    fun verifyInsideBaseDir(target: File, baseDir: File) {
        val baseCanonical = baseDir.canonicalPath
        val targetCanonical = target.canonicalPath
        require(targetCanonical.startsWith(baseCanonical + File.separator)) {
            "Path escapes allowed storage directory."
        }
    }

    suspend fun importUriToDocuments(uri: Uri, preferredExt: String = "pdf"): ImportedFileResult =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val resolvedName = queryDisplayName(uri)?.takeIf { it.isNotBlank() }
                ?: "Imported_${System.currentTimeMillis()}.$preferredExt"
            val rawExt = if (resolvedName.contains('.')) {
                resolvedName.substringAfterLast('.').lowercase(Locale.US)
            } else {
                ""
            }
            val ext = rawExt.takeIf { it.length in 1..6 && it.all(Char::isLetterOrDigit) } ?: preferredExt
            val destFile = createUniqueFile(documentsDir, resolvedName, ext)

            val inputStream = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
                ?: if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                    runCatching { FileInputStream(File(uri.path!!)) }.getOrNull()
                } else {
                    null
                }

            inputStream?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Unable to read selected file.")

            val rawMime = context.contentResolver.getType(uri)
            val mimeType = if (ext == "pdf" || rawMime?.contains("pdf", ignoreCase = true) == true) {
                "application/pdf"
            } else {
                rawMime ?: guessMimeType(ext)
            }
            val pageCount = if (ext == "pdf") countPdfPagesSafe(destFile) else 1
            ImportedFileResult(
                file = destFile,
                displayName = destFile.name,
                mimeType = mimeType,
                sizeBytes = destFile.length(),
                pageCount = pageCount
            )
        }

    suspend fun exportFileToUri(sourceFile: File, targetUri: Uri) = withContext(Dispatchers.IO) {
        require(sourceFile.exists()) { "Source file does not exist." }
        context.contentResolver.openOutputStream(targetUri)?.use { out ->
            FileInputStream(sourceFile).use { input ->
                input.copyTo(out)
            }
        } ?: throw IllegalStateException("Unable to write to chosen export location.")
    }

    fun queryDisplayName(uri: Uri): String? {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull()?.takeIf { it.isNotBlank() }

        if (queried != null) return queried

        // Fallback for file:// URIs or content providers (e.g. WhatsApp/File Managers) omitting DISPLAY_NAME
        val segment = uri.lastPathSegment
            ?.substringAfterLast('/')
            ?.substringAfterLast(':')
            ?.takeIf { it.isNotBlank() }
        return segment
    }

    fun countPdfPagesSafe(file: File, password: String = ""): Int {
        return runCatching {
            PDDocument.load(file, password).use { doc ->
                max(1, doc.numberOfPages)
            }
        }.getOrDefault(1)
    }

    suspend fun decodeSampledBitmapFromUri(uri: Uri, maxDimension: Int = 2048): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, boundsOpts)
                }
                val rawW = boundsOpts.outWidth
                val rawH = boundsOpts.outHeight
                if (rawW <= 0 || rawH <= 0) return@runCatching null

                var sampleSize = 1
                while (rawW / sampleSize > maxDimension || rawH / sampleSize > maxDimension) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val rawBitmap = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                } ?: return@runCatching null

                val rotation = context.contentResolver.openInputStream(uri)?.use { stream ->
                    exifRotationDegrees(ExifInterface(stream))
                } ?: 0
                rotateBitmapIfNeeded(rawBitmap, rotation)
            }.getOrNull()
        }

    suspend fun decodeSampledBitmapFromFile(file: File, maxDimension: Int = 2048): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
                val rawW = boundsOpts.outWidth
                val rawH = boundsOpts.outHeight
                if (rawW <= 0 || rawH <= 0) return@runCatching null

                var sampleSize = 1
                while (rawW / sampleSize > maxDimension || rawH / sampleSize > maxDimension) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val rawBitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return@runCatching null
                val rotation = runCatching { exifRotationDegrees(ExifInterface(file.absolutePath)) }.getOrDefault(0)
                rotateBitmapIfNeeded(rawBitmap, rotation)
            }.getOrNull()
        }

    private fun exifRotationDegrees(exif: ExifInterface): Int {
        return when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    }

    private fun rotateBitmapIfNeeded(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) bitmap.recycle()
        return rotated
    }

    fun getFileProviderUri(file: File): Uri {
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun createShareIntent(file: File, mimeType: String = "application/pdf"): Intent {
        val contentUri = getFileProviderUri(file)
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun printPdfDocument(file: File, jobName: String = file.nameWithoutExtension) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(file).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.localizedMessage)
                }
            }
        }
        printManager.print(jobName, adapter, null)
    }

    suspend fun getTempCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        calculateDirSize(tempDir)
    }

    suspend fun clearTempFiles(): Int = withContext(Dispatchers.IO) {
        var count = 0
        tempDir.listFiles()?.forEach { file ->
            if (file.deleteRecursively()) count++
        }
        count
    }

    private fun calculateDirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun guessMimeType(ext: String): String = when (ext.lowercase(Locale.US)) {
        "pdf" -> "application/pdf"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "txt" -> "text/plain"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        else -> "application/octet-stream"
    }

    companion object {
        fun formatFileSize(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
            val mb = kb / 1024.0
            return String.format(Locale.US, "%.2f MB", mb)
        }

        fun formatTimestamp(epochMs: Long): String {
            if (epochMs <= 0L) return "Never"
            return SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.getDefault()).format(Date(epochMs))
        }
    }
}

data class ImportedFileResult(
    val file: File,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val pageCount: Int
)
