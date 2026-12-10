package com.example.pdfreader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class PdfMetadataInfo(
    val fileName: String,
    val fileSizeBytes: Long,
    val pageCount: Int,
    val title: String,
    val author: String,
    val subject: String,
    val keywords: String,
    val creator: String,
    val isEncrypted: Boolean
)

data class PdfSearchMatch(
    val pageIndex: Int,
    val snippet: String,
    val matchCountOnPage: Int
)

/**
 * Memory-safe PDF rendering and text inspection engine.
 * Uses Android PdfRenderer for fast page bitmaps with a bounded LRU cache
 * and Apache PDFBox for password decryption, text search, and metadata reading.
 */
class PdfRendererEngine(private val tempDir: File) {
    private val mutex = Mutex()
    private var fileDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    private var unlockedFile: File? = null
    private var currentSourceFile: File? = null
    private var currentPassword: String = ""

    // Keep max ~16MB of rendered pages in RAM to prevent OOM on low-RAM devices
    private val bitmapCache = object : LruCache<String, Bitmap>(16 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    sealed interface OpenResult {
        data class Opened(val pageCount: Int, val metadata: PdfMetadataInfo) : OpenResult
        data object PasswordRequired : OpenResult
        data class Error(val message: String) : OpenResult
    }

    suspend fun openPdf(file: File, password: String = ""): OpenResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeInternal()
            if (!file.exists()) return@withContext OpenResult.Error("File not found on device.")
            currentSourceFile = file
            currentPassword = password

            var renderTarget = file
            val metadata: PdfMetadataInfo
            try {
                PDDocument.load(file, password).use { doc ->
                    val info = doc.documentInformation
                    val encrypted = doc.isEncrypted
                    metadata = PdfMetadataInfo(
                        fileName = file.name,
                        fileSizeBytes = file.length(),
                        pageCount = doc.numberOfPages,
                        title = info?.title.orEmpty(),
                        author = info?.author.orEmpty(),
                        subject = info?.subject.orEmpty(),
                        keywords = info?.keywords.orEmpty(),
                        creator = info?.creator.orEmpty(),
                        isEncrypted = encrypted
                    )
                    if (encrypted) {
                        // Decrypt into an app-private temp file so Android PdfRenderer can render it
                        doc.isAllSecurityToBeRemoved = true
                        val tempUnlocked = File(tempDir, "unlocked_${System.nanoTime()}.pdf")
                        doc.save(tempUnlocked)
                        unlockedFile = tempUnlocked
                        renderTarget = tempUnlocked
                    }
                }
            } catch (_: InvalidPasswordException) {
                return@withContext OpenResult.PasswordRequired
            } catch (e: Exception) {
                return@withContext OpenResult.Error(e.localizedMessage ?: "Failed to open PDF.")
            }

            return@withContext try {
                val pfd = ParcelFileDescriptor.open(renderTarget, ParcelFileDescriptor.MODE_READ_ONLY)
                val renderer = PdfRenderer(pfd)
                fileDescriptor = pfd
                pdfRenderer = renderer
                OpenResult.Opened(renderer.pageCount, metadata)
            } catch (e: Exception) {
                OpenResult.Error(e.localizedMessage ?: "Unable to render PDF pages.")
            }
        }
    }

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int = 1080): Bitmap? =
        withContext(Dispatchers.IO) {
            val cacheKey = "${pageIndex}_$targetWidthPx"
            bitmapCache.get(cacheKey)?.let { if (!it.isRecycled) return@withContext it }

            mutex.withLock {
                val renderer = pdfRenderer ?: return@withContext null
                if (pageIndex !in 0 until renderer.pageCount) return@withContext null
                runCatching {
                    renderer.openPage(pageIndex).use { page ->
                        val clampedW = targetWidthPx.coerceIn(160, 1600)
                        val aspect = page.height.toFloat() / page.width.coerceAtLeast(1)
                        val clampedH = (clampedW * aspect).toInt().coerceIn(160, 2200)
                        val bitmap = Bitmap.createBitmap(clampedW, clampedH, Bitmap.Config.ARGB_8888)
                        Canvas(bitmap).drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmapCache.put(cacheKey, bitmap)
                        bitmap
                    }
                }.getOrNull()
            }
        }

    suspend fun searchText(query: String): List<PdfSearchMatch> = withContext(Dispatchers.IO) {
        val file = currentSourceFile ?: return@withContext emptyList()
        if (query.isBlank() || !file.exists()) return@withContext emptyList()
        val matches = mutableListOf<PdfSearchMatch>()
        runCatching {
            PDDocument.load(file, currentPassword).use { doc ->
                val stripper = PDFTextStripper()
                val lowerQ = query.lowercase()
                for (p in 1..doc.numberOfPages) {
                    stripper.startPage = p
                    stripper.endPage = p
                    val text = stripper.getText(doc)
                    val lowerText = text.lowercase()
                    var idx = lowerText.indexOf(lowerQ)
                    if (idx >= 0) {
                        var count = 0
                        var scan = idx
                        while (scan >= 0) {
                            count++
                            scan = lowerText.indexOf(lowerQ, scan + lowerQ.length)
                        }
                        val snippetStart = (idx - 32).coerceAtLeast(0)
                        val snippetEnd = (idx + query.length + 52).coerceAtMost(text.length)
                        val snippet = text.substring(snippetStart, snippetEnd).replace('\n', ' ').trim()
                        matches.add(PdfSearchMatch(pageIndex = p - 1, snippet = "…$snippet…", matchCountOnPage = count))
                    }
                }
            }
        }
        matches
    }

    suspend fun extractAllText(maxChars: Int = 25_000): String = withContext(Dispatchers.IO) {
        val file = currentSourceFile ?: return@withContext ""
        if (!file.exists()) return@withContext ""
        runCatching {
            PDDocument.load(file, currentPassword).use { doc ->
                val text = PDFTextStripper().getText(doc).trim()
                if (text.length > maxChars) text.take(maxChars) else text
            }
        }.getOrDefault("")
    }

    suspend fun close() = withContext(Dispatchers.IO) {
        mutex.withLock { closeInternal() }
    }

    private fun closeInternal() {
        bitmapCache.evictAll()
        runCatching { pdfRenderer?.close() }
        runCatching { fileDescriptor?.close() }
        runCatching { unlockedFile?.delete() }
        pdfRenderer = null
        fileDescriptor = null
        unlockedFile = null
    }
}
