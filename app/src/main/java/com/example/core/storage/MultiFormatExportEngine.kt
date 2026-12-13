package com.example.core.storage

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.core.repository.DocumentRepository
import com.example.scanner.ImageProcessingEngine
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

enum class ExportOutputFormat(
    val chipLabel: String,
    val shortLabel: String,
    val extension: String,
    val mimeType: String
) {
    PDF("PDF (.pdf)", "PDF", "pdf", "application/pdf"),
    PNG("PNG (.png)", "PNG", "png", "image/png"),
    JPEG("JPEG (.jpg)", "JPEG", "jpg", "image/jpeg")
}

enum class ExportSourceKind {
    PDF,
    IMAGES,
    OTHER_FILE
}

data class ExportSource(
    val title: String,
    val summary: String,
    val baseName: String,
    val files: List<File>,
    val sourceKind: ExportSourceKind,
    val defaultFormat: ExportOutputFormat = ExportOutputFormat.PDF,
    val savedDocumentId: Long? = null,
    val pageCount: Int = 1,
    val nativeMimeType: String = "application/pdf",
    val pdfPassword: String? = null
)

data class SavedDeviceExportResult(
    val savedFileNames: List<String>,
    val formatLabel: String,
    val locationLabel: String
)

object MultiFormatExportEngine {

    /**
     * Converts the given [source] to the requested [targetFormat] on-device without modifying
     * the original source files. Supports PDF <-> PNG/JPEG and Image(s) <-> PDF/PNG/JPEG.
     */
    suspend fun convertSourceToFiles(
        fileManager: DocumentFileManager,
        source: ExportSource,
        targetFormat: ExportOutputFormat,
        outputDir: File
    ): Pair<List<File>, String> = withContext(Dispatchers.IO) {
        outputDir.mkdirs()
        val validFiles = source.files.filter { it.exists() && it.length() > 0L }
        require(validFiles.isNotEmpty()) { "No output file found to export." }

        val cleanBase = sanitizeBaseName(source.baseName)

        when (source.sourceKind) {
            ExportSourceKind.OTHER_FILE -> {
                val outFiles = validFiles.mapIndexed { idx, file ->
                    val ext = file.extension.ifBlank { "txt" }
                    val targetName = if (validFiles.size == 1) "$cleanBase.$ext" else "${cleanBase}_${idx + 1}.$ext"
                    val dest = File(outputDir, targetName)
                    if (file.absolutePath != dest.absolutePath) {
                        file.copyTo(dest, overwrite = true)
                    }
                    dest
                }
                outFiles to source.nativeMimeType
            }

            ExportSourceKind.PDF -> {
                val pdfFile = validFiles.first()
                when (targetFormat) {
                    ExportOutputFormat.PDF -> {
                        val dest = File(outputDir, "$cleanBase.pdf")
                        if (pdfFile.absolutePath != dest.absolutePath) {
                            pdfFile.copyTo(dest, overwrite = true)
                        }
                        listOf(dest) to ExportOutputFormat.PDF.mimeType
                    }

                    ExportOutputFormat.PNG, ExportOutputFormat.JPEG -> {
                        val rendered = renderPdfToImages(
                            pdfFile = pdfFile,
                            outputDir = outputDir,
                            baseName = cleanBase,
                            targetFormat = targetFormat,
                            password = source.pdfPassword
                        )
                        rendered to targetFormat.mimeType
                    }
                }
            }

            ExportSourceKind.IMAGES -> {
                when (targetFormat) {
                    ExportOutputFormat.PDF -> {
                        val bitmaps = mutableListOf<Bitmap>()
                        try {
                            for (imgFile in validFiles) {
                                val bmp = fileManager.decodeSampledBitmapFromFile(imgFile, maxDimension = 2200)
                                    ?: throw IllegalStateException("Could not decode image: ${imgFile.name}")
                                bitmaps.add(bmp)
                            }
                            val outPdf = File(outputDir, "$cleanBase.pdf")
                            ImageProcessingEngine.exportBitmapsToPdf(
                                bitmaps = bitmaps,
                                outputPdfFile = outPdf,
                                jpegQuality = 0.92f,
                                maxDimension = 2200
                            )
                            listOf(outPdf) to ExportOutputFormat.PDF.mimeType
                        } finally {
                            bitmaps.forEach { if (!it.isRecycled) it.recycle() }
                        }
                    }

                    ExportOutputFormat.PNG, ExportOutputFormat.JPEG -> {
                        val outFiles = mutableListOf<File>()
                        validFiles.forEachIndexed { idx, imgFile ->
                            val bmp = fileManager.decodeSampledBitmapFromFile(imgFile, maxDimension = 2400)
                                ?: throw IllegalStateException("Could not decode image: ${imgFile.name}")
                            try {
                                val fileName = if (validFiles.size == 1) {
                                    "$cleanBase.${targetFormat.extension}"
                                } else {
                                    "${cleanBase}_page_${idx + 1}.${targetFormat.extension}"
                                }
                                val dest = File(outputDir, fileName)
                                encodeBitmap(bmp, dest, targetFormat)
                                outFiles.add(dest)
                            } finally {
                                if (!bmp.isRecycled) bmp.recycle()
                            }
                        }
                        outFiles to targetFormat.mimeType
                    }
                }
            }
        }
    }

    /**
     * Converts (if needed) and saves output file(s) directly into public `Downloads/SF PDF Tools`
     * while silently recording newly generated PDF/image outputs in the Documents library.
     */
    suspend fun saveToDevice(
        fileManager: DocumentFileManager,
        repository: DocumentRepository,
        source: ExportSource,
        targetFormat: ExportOutputFormat
    ): SavedDeviceExportResult = withContext(Dispatchers.IO) {
        val stagingDir = File(fileManager.tempDir, "device_export_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val (files, mimeType) = convertSourceToFiles(fileManager, source, targetFormat, stagingDir)
            val savedInfos = mutableListOf<SavedDeviceFileInfo>()

            files.forEach { file ->
                val saved = fileManager.saveFileToDeviceDownloads(
                    sourceFile = file,
                    desiredDisplayName = file.name,
                    mimeType = mimeType
                )
                savedInfos.add(saved)
            }

            // Silently mirror single-file PDF/image into app Documents DB if not yet registered or format changed
            val formatChanged = source.sourceKind != ExportSourceKind.OTHER_FILE && targetFormat != source.defaultFormat
            if ((formatChanged || source.savedDocumentId == null) && files.size == 1 && source.sourceKind != ExportSourceKind.OTHER_FILE) {
                runCatching {
                    val f = files.first()
                    val internalCopy = fileManager.createUniqueFile(
                        fileManager.documentsDir,
                        f.nameWithoutExtension,
                        f.extension
                    )
                    f.copyTo(internalCopy, overwrite = true)
                    val pages = if (targetFormat == ExportOutputFormat.PDF) {
                        fileManager.countPdfPagesSafe(internalCopy, source.pdfPassword.orEmpty())
                    } else 1
                    repository.registerLocalFile(
                        file = internalCopy,
                        displayName = internalCopy.name,
                        mimeType = mimeType,
                        pageCount = pages
                    )
                }
            }

            val formatLabel = if (source.sourceKind == ExportSourceKind.OTHER_FILE) {
                files.firstOrNull()?.extension?.uppercase() ?: "FILE"
            } else {
                targetFormat.shortLabel
            }

            SavedDeviceExportResult(
                savedFileNames = savedInfos.map { it.displayName },
                formatLabel = formatLabel,
                locationLabel = "Downloads/SF PDF Tools"
            )
        } finally {
            stagingDir.deleteRecursively()
        }
    }

    /**
     * Prepares converted file(s) in a clean FileProvider-accessible directory for immediate sharing.
     */
    suspend fun prepareForShare(
        fileManager: DocumentFileManager,
        source: ExportSource,
        targetFormat: ExportOutputFormat
    ): Pair<List<File>, String> = withContext(Dispatchers.IO) {
        val shareRoot = File(fileManager.tempDir, "share_exports").apply { mkdirs() }
        // Keep share cache tidy by clearing previous sub-sessions
        shareRoot.listFiles()?.forEach { child ->
            if (System.currentTimeMillis() - child.lastModified() > 5 * 60 * 1000L) {
                child.deleteRecursively()
            }
        }
        val sessionDir = File(shareRoot, "share_${System.currentTimeMillis()}").apply { mkdirs() }
        convertSourceToFiles(fileManager, source, targetFormat, sessionDir)
    }

    private fun renderPdfToImages(
        pdfFile: File,
        outputDir: File,
        baseName: String,
        targetFormat: ExportOutputFormat,
        password: String?
    ): List<File> {
        var tempDecrypted: File? = null
        val renderableFile = if (!password.isNullOrEmpty()) {
            val dec = File(outputDir, "_unlocked_${System.currentTimeMillis()}.pdf")
            PDDocument.load(pdfFile, password).use { doc ->
                doc.isAllSecurityToBeRemoved = true
                doc.save(dec)
            }
            tempDecrypted = dec
            dec
        } else {
            pdfFile
        }

        val outFiles = mutableListOf<File>()
        try {
            ParcelFileDescriptor.open(renderableFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val pageCount = renderer.pageCount
                    require(pageCount > 0) { "This PDF has no renderable pages." }

                    for (index in 0 until pageCount) {
                        renderer.openPage(index).use { page ->
                            val targetW = 1800
                            val rawScale = targetW.toFloat() / max(1, page.width).toFloat()
                            val clampedH = (page.height * rawScale).roundToInt().coerceAtMost(2600)
                            val finalW = if (page.height * rawScale > 2600f) {
                                (page.width * (2600f / max(1, page.height).toFloat())).roundToInt().coerceAtLeast(300)
                            } else {
                                targetW
                            }

                            val bitmap = Bitmap.createBitmap(finalW, clampedH.coerceAtLeast(300), Bitmap.Config.ARGB_8888)
                            try {
                                bitmap.eraseColor(Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                                val fileName = if (pageCount == 1) {
                                    "$baseName.${targetFormat.extension}"
                                } else {
                                    "${baseName}_page_${index + 1}.${targetFormat.extension}"
                                }
                                val dest = File(outputDir, fileName)
                                encodeBitmap(bitmap, dest, targetFormat)
                                outFiles.add(dest)
                            } finally {
                                if (!bitmap.isRecycled) bitmap.recycle()
                            }
                        }
                    }
                }
            }
        } finally {
            tempDecrypted?.delete()
        }
        return outFiles
    }

    private fun encodeBitmap(source: Bitmap, dest: File, format: ExportOutputFormat) {
        if (format == ExportOutputFormat.PNG) {
            FileOutputStream(dest).use { out ->
                source.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.flush()
            }
        } else {
            // Composite onto opaque white background so transparent PNGs never turn black in JPEG
            val flat = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(flat)
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(source, 0f, 0f, null)
                FileOutputStream(dest).use { out ->
                    flat.compress(Bitmap.CompressFormat.JPEG, 95, out)
                    out.flush()
                }
            } finally {
                if (!flat.isRecycled) flat.recycle()
            }
        }
    }

    private fun sanitizeBaseName(raw: String): String {
        val noExt = raw.substringBeforeLast('.')
        return noExt
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .trim()
            .ifBlank { "SF_PDF_Tools_Output" }
            .take(64)
    }
}
