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
import java.util.concurrent.ConcurrentHashMap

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
    private var cachedPageCount: Int = 0

    // Cached word/character coordinate layers per page for instant search highlighting and text selection
    private val textLayerCache = ConcurrentHashMap<Int, PdfPageTextLayer>()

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
                cachedPageCount = renderer.pageCount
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

    /**
     * Returns the cached selectable text layer (word + character normalized rects) for [pageIndex].
     * Uses PDFBox embedded text first and falls back to offline ML Kit OCR for scanned image pages.
     */
    suspend fun getPageTextLayer(
        pageIndex: Int,
        allowOcrFallback: Boolean = true,
        preferDevanagari: Boolean = false
    ): PdfPageTextLayer {
        textLayerCache[pageIndex]?.let { cached ->
            if (cached.words.isNotEmpty() || !allowOcrFallback || cached.isFromOcr) {
                return cached
            }
        }
        val file = currentSourceFile ?: return PdfPageTextLayer(pageIndex, emptyList(), "", isFromOcr = false)
        val embedded = PdfTextLayerEngine.extractEmbeddedPage(file, currentPassword, pageIndex)
        if (embedded.words.isNotEmpty() || !allowOcrFallback) {
            textLayerCache[pageIndex] = embedded
            return embedded
        }
        val ocrLayer = PdfTextLayerEngine.extractOcrPageLayer(
            engine = this,
            pageIndex = pageIndex,
            preferDevanagari = preferDevanagari
        )
        textLayerCache[pageIndex] = ocrLayer
        return ocrLayer
    }

    /**
     * Searches ALL pages (Page 1 to last page) for [query], computing exact normalized
     * bounding boxes for every occurrence and clean UTF-8 / Devanagari snippets.
     * Automatically falls back to offline ML Kit OCR on scanned/image-only pages.
     */
    suspend fun searchAllPages(
        query: String,
        onProgress: ((scannedPages: Int, totalPages: Int) -> Unit)? = null
    ): PdfMultiPageSearchResult = withContext(Dispatchers.IO) {
        val normalizedQuery = PdfTextLayerEngine.normalizeDisplayText(query).trim()
        val file = currentSourceFile
        if (normalizedQuery.isEmpty() || file == null || !file.exists()) {
            return@withContext PdfMultiPageSearchResult(query, emptyList(), emptyList())
        }

        val preferDevanagari = PdfTextLayerEngine.containsDevanagari(normalizedQuery)
        var totalPages = cachedPageCount

        // Pass 1: Fast single-open PDFBox embedded coordinate extraction across all uncached pages
        val ocrCandidatePages = mutableListOf<Int>()
        runCatching {
            PDDocument.load(file, currentPassword).use { doc ->
                totalPages = doc.numberOfPages
                for (p in 0 until totalPages) {
                    val existing = textLayerCache[p]
                    if (existing != null) {
                        if (existing.words.isEmpty() && !existing.isFromOcr) {
                            ocrCandidatePages.add(p)
                        }
                    } else {
                        val layer = PdfTextLayerEngine.extractEmbeddedPageFromDocument(doc, p)
                        if (layer.words.isNotEmpty()) {
                            textLayerCache[p] = layer
                        } else {
                            ocrCandidatePages.add(p)
                        }
                    }
                }
            }
        }

        if (totalPages <= 0) {
            return@withContext PdfMultiPageSearchResult(normalizedQuery, emptyList(), emptyList())
        }

        // Pass 2: Match across ALL pages in strict page order (running offline OCR fallback on scanned pages)
        val allOccurrences = mutableListOf<PdfSearchOccurrence>()
        val pageSummaries = mutableListOf<PdfPageMatchSummary>()
        val ocrSet = ocrCandidatePages.toHashSet()

        for (p in 0 until totalPages) {
            val layer = if (p in ocrSet) {
                val ocrLayer = PdfTextLayerEngine.extractOcrPageLayer(
                    engine = this@PdfRendererEngine,
                    pageIndex = p,
                    preferDevanagari = preferDevanagari
                )
                textLayerCache[p] = ocrLayer
                ocrLayer
            } else {
                val existing = textLayerCache[p]
                if (existing != null && existing.isFromOcr && preferDevanagari && !PdfTextLayerEngine.containsDevanagari(existing.fullText)) {
                    val devLayer = PdfTextLayerEngine.extractOcrPageLayer(
                        engine = this@PdfRendererEngine,
                        pageIndex = p,
                        preferDevanagari = true
                    )
                    if (devLayer.words.isNotEmpty()) {
                        textLayerCache[p] = devLayer
                        devLayer
                    } else {
                        existing
                    }
                } else {
                    existing ?: PdfPageTextLayer(p, emptyList(), "", isFromOcr = false)
                }
            }

            val pageOccurrences = PdfTextLayerEngine.findOccurrencesInPage(
                layer = layer,
                normalizedQuery = normalizedQuery,
                startingOccurrenceIndex = allOccurrences.size
            )
            if (pageOccurrences.isNotEmpty()) {
                val firstOccIdx = pageOccurrences.first().occurrenceIndex
                allOccurrences.addAll(pageOccurrences)
                pageSummaries.add(
                    PdfPageMatchSummary(
                        pageIndex = p,
                        matchCount = pageOccurrences.size,
                        firstOccurrenceIndex = firstOccIdx,
                        snippet = pageOccurrences.first().snippet
                    )
                )
            }
            onProgress?.invoke(p + 1, totalPages)
        }

        PdfMultiPageSearchResult(
            query = normalizedQuery,
            occurrences = allOccurrences,
            pageSummaries = pageSummaries
        )
    }

    suspend fun searchText(query: String): List<PdfSearchMatch> = withContext(Dispatchers.IO) {
        val result = searchAllPages(query)
        result.pageSummaries.map { summary ->
            PdfSearchMatch(
                pageIndex = summary.pageIndex,
                snippet = summary.snippet,
                matchCountOnPage = summary.matchCount
            )
        }
    }

    suspend fun extractAllText(maxChars: Int = 25_000): String = withContext(Dispatchers.IO) {
        val file = currentSourceFile ?: return@withContext ""
        if (!file.exists()) return@withContext ""
        runCatching {
            PDDocument.load(file, currentPassword).use { doc ->
                val text = PdfTextLayerEngine.normalizeDisplayText(PDFTextStripper().getText(doc)).trim()
                if (text.length > maxChars) text.take(maxChars) else text
            }
        }.getOrDefault("")
    }

    suspend fun close() = withContext(Dispatchers.IO) {
        mutex.withLock { closeInternal() }
    }

    private fun closeInternal() {
        bitmapCache.evictAll()
        textLayerCache.clear()
        cachedPageCount = 0
        runCatching { pdfRenderer?.close() }
        runCatching { fileDescriptor?.close() }
        runCatching { unlockedFile?.delete() }
        pdfRenderer = null
        fileDescriptor = null
        unlockedFile = null
    }
}
