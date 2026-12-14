package com.example.ai

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.max

data class ExtractedPdfImage(
    val id: String,
    val pageNumber: Int,
    val width: Int,
    val height: Int,
    val file: File
)

object PdfImageExtractorEngine {

    private const val MAX_EXTRACTED_IMAGES = 48
    private const val MIN_IMAGE_EDGE_PX = 40
    private const val MAX_SAVED_DIMENSION_PX = 2400

    /**
     * Extracts embedded raster images (PDImageXObject) from every page of a PDF completely offline
     * using Apache PDFBox, recycling Bitmaps immediately for safe memory behavior on large PDFs.
     */
    suspend fun extractImages(
        pdfFile: File,
        outputDir: File
    ): List<ExtractedPdfImage> = withContext(Dispatchers.IO) {
        require(pdfFile.exists() && pdfFile.length() > 0L) { "PDF file not found." }
        val sessionDir = File(outputDir, "extracted_imgs_${System.currentTimeMillis()}").apply { mkdirs() }
        val results = mutableListOf<ExtractedPdfImage>()
        val baseTitle = pdfFile.nameWithoutExtension
            .replace(Regex("[^a-zA-Z0-9_-]"), "_")
            .take(32)
            .ifBlank { "PDF" }

        PDDocument.load(pdfFile).use { document ->
            val totalPages = document.numberOfPages
            for (pageIndex in 0 until totalPages) {
                if (results.size >= MAX_EXTRACTED_IMAGES) break
                val page = document.getPage(pageIndex)
                val resources = page.resources ?: continue
                collectImagesFromResources(
                    resources = resources,
                    pageNumber = pageIndex + 1,
                    baseTitle = baseTitle,
                    sessionDir = sessionDir,
                    results = results,
                    depth = 0
                )
            }
        }
        results
    }

    private fun collectImagesFromResources(
        resources: PDResources,
        pageNumber: Int,
        baseTitle: String,
        sessionDir: File,
        results: MutableList<ExtractedPdfImage>,
        depth: Int
    ) {
        if (depth > 4 || results.size >= MAX_EXTRACTED_IMAGES) return
        val names = runCatching { resources.xObjectNames }.getOrNull() ?: return
        for (name in names) {
            if (results.size >= MAX_EXTRACTED_IMAGES) break
            val xObject = runCatching { resources.getXObject(name) }.getOrNull() ?: continue
            when (xObject) {
                is PDImageXObject -> {
                    if (xObject.width < MIN_IMAGE_EDGE_PX || xObject.height < MIN_IMAGE_EDGE_PX) continue
                    val rawBmp = runCatching { xObject.image }.getOrNull() ?: continue
                    var workingBmp: Bitmap? = rawBmp
                    try {
                        val maxEdge = max(rawBmp.width, rawBmp.height)
                        if (maxEdge > MAX_SAVED_DIMENSION_PX) {
                            val scale = MAX_SAVED_DIMENSION_PX.toFloat() / maxEdge.toFloat()
                            val newW = (rawBmp.width * scale).toInt().coerceAtLeast(1)
                            val newH = (rawBmp.height * scale).toInt().coerceAtLeast(1)
                            workingBmp = Bitmap.createScaledBitmap(rawBmp, newW, newH, true)
                            if (workingBmp != rawBmp) rawBmp.recycle()
                        }
                        val bmp = workingBmp ?: continue
                        val idx = results.size + 1
                        val outFile = File(sessionDir, "${baseTitle}_p${pageNumber}_img${idx}.png")
                        FileOutputStream(outFile).use { fos ->
                            bmp.compress(Bitmap.CompressFormat.PNG, 95, fos)
                            fos.flush()
                        }
                        if (outFile.exists() && outFile.length() > 0L) {
                            results.add(
                                ExtractedPdfImage(
                                    id = "p${pageNumber}_$idx",
                                    pageNumber = pageNumber,
                                    width = bmp.width,
                                    height = bmp.height,
                                    file = outFile
                                )
                            )
                        }
                    } finally {
                        if (workingBmp != null && !workingBmp.isRecycled) {
                            workingBmp.recycle()
                        }
                        if (!rawBmp.isRecycled) {
                            rawBmp.recycle()
                        }
                    }
                }
                is PDFormXObject -> {
                    val nested = xObject.resources
                    if (nested != null) {
                        collectImagesFromResources(
                            resources = nested,
                            pageNumber = pageNumber,
                            baseTitle = baseTitle,
                            sessionDir = sessionDir,
                            results = results,
                            depth = depth + 1
                        )
                    }
                }
            }
        }
    }

    /**
     * Saves an extracted image file to the Android device Gallery (`Pictures/SF PDF Tools`)
     * using zero-permission MediaStore.Images on Android 10+ and app-scoped Pictures fallback on API 24-28.
     */
    suspend fun saveImageToGallery(
        context: Context,
        imageFile: File
    ): String = withContext(Dispatchers.IO) {
        require(imageFile.exists() && imageFile.length() > 0L) { "Extracted image file not found." }
        val displayName = imageFile.name
        val mime = if (imageFile.extension.equals("jpg", true) || imageFile.extension.equals("jpeg", true)) {
            "image/jpeg"
        } else {
            "image/png"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/SF PDF Tools")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create image in device Gallery.")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(imageFile).use { input ->
                        input.copyTo(out, bufferSize = 32 * 1024)
                        out.flush()
                    }
                } ?: throw IllegalStateException("Unable to write image to Gallery.")
                val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
                "Pictures/SF PDF Tools/$displayName"
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
            val outDir = File(baseDir, "SF PDF Tools").apply { mkdirs() }
            val dest = File(outDir, displayName)
            FileInputStream(imageFile).use { input ->
                FileOutputStream(dest).use { out ->
                    input.copyTo(out, bufferSize = 32 * 1024)
                    out.flush()
                }
            }
            "Pictures/SF PDF Tools/${dest.name}"
        }
    }
}
