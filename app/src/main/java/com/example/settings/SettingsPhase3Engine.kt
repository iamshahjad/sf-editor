package com.example.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.core.SfEditorContainer
import com.example.core.preferences.CompressionLevelPref
import com.example.core.preferences.DefaultSaveLocation
import com.example.security.BiometricAvailability
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class StorageBreakdown(
    val documentsBytes: Long = 0L,
    val documentsCount: Int = 0,
    val vaultBytes: Long = 0L,
    val vaultCount: Int = 0,
    val trashedBytes: Long = 0L,
    val trashedCount: Int = 0,
    val tempCacheBytes: Long = 0L
) {
    val totalBytes: Long get() = documentsBytes + vaultBytes + trashedBytes + tempCacheBytes
}

data class BackupSummary(
    val documentCount: Int,
    val folderCount: Int,
    val archivedBytes: Long
)

data class RestoreSummary(
    val restoredSettings: Boolean,
    val restoredFolders: Int,
    val restoredDocuments: Int
)

data class PermissionStatusSnapshot(
    val cameraGranted: Boolean,
    val biometricAvailability: BiometricAvailability,
    val storageSafReady: Boolean = true
)

object FileNamingFormatter {
    val availableTokens = listOf("{Type}", "{Date}", "{Time}", "{Title}")

    fun formatPreview(
        pattern: String,
        type: String = "Scan",
        title: String = "Document",
        extension: String = "pdf"
    ): String {
        val now = Date()
        val dateStr = SimpleDateFormat("yyyyMMdd", Locale.US).format(now)
        val timeStr = SimpleDateFormat("HHmm", Locale.US).format(now)
        val resolved = pattern
            .ifBlank { "{Type}_{Date}_{Time}" }
            .replace("{Type}", type, ignoreCase = true)
            .replace("{Date}", dateStr, ignoreCase = true)
            .replace("{Time}", timeStr, ignoreCase = true)
            .replace("{Title}", title, ignoreCase = true)
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .trim()
            .ifBlank { "${type}_${dateStr}" }
        val cleanExt = extension.lowercase(Locale.US).trimStart('.').ifBlank { "pdf" }
        return "$resolved.$cleanExt"
    }
}

object SettingsPhase3Engine {

    private const val MAX_BACKUP_DOCS_BYTES = 150L * 1024L * 1024L

    suspend fun analyzeStorage(container: SfEditorContainer): StorageBreakdown = withContext(Dispatchers.IO) {
        val fm = container.fileManager
        val trashedDocs = runCatching { container.database.documentDao().getTrashedDocumentsOnce() }
            .getOrDefault(emptyList())
        val trashedPaths = mutableSetOf<String>()
        var trashedBytes = 0L
        for (doc in trashedDocs) {
            val f = File(doc.filePath)
            if (f.exists() && f.isFile) {
                runCatching { trashedPaths.add(f.canonicalPath) }
                trashedBytes += f.length()
            }
        }

        var docBytes = 0L
        var docCount = 0
        listOf(fm.documentsDir, fm.exportsDir).forEach { dir ->
            if (dir.exists()) {
                dir.walkTopDown().filter { it.isFile }.forEach { f ->
                    val canonical = runCatching { f.canonicalPath }.getOrDefault(f.absolutePath)
                    if (canonical !in trashedPaths) {
                        docBytes += f.length()
                        docCount++
                    }
                }
            }
        }

        var vaultBytes = 0L
        var vaultCount = 0
        if (fm.vaultDir.exists()) {
            fm.vaultDir.walkTopDown().filter { it.isFile }.forEach { f ->
                vaultBytes += f.length()
                vaultCount++
            }
        }

        val tempBytes = fm.getTempCacheSizeBytes()
        StorageBreakdown(
            documentsBytes = docBytes,
            documentsCount = docCount,
            vaultBytes = vaultBytes,
            vaultCount = vaultCount,
            trashedBytes = trashedBytes,
            trashedCount = trashedDocs.size,
            tempCacheBytes = tempBytes
        )
    }

    suspend fun createLocalBackupZip(
        context: Context,
        container: SfEditorContainer,
        targetUri: Uri
    ): BackupSummary = withContext(Dispatchers.IO) {
        val settings = container.preferences.getCurrentSettings()
        val folders = container.repository.allFolders.first()
        val docs = container.database.documentDao().getAllPublicDocumentsOnce()

        val settingsJson = JSONObject().apply {
            put("themeMode", settings.themeMode.name)
            put("defaultScanFilter", settings.defaultScanFilter)
            put("isGridView", settings.isGridView)
            put("defaultSaveLocation", settings.defaultSaveLocation.name)
            put("defaultExportFormat", settings.defaultExportFormat)
            put("defaultCompressionLevel", settings.defaultCompressionLevel.name)
            put("isAutoSaveEnabled", settings.isAutoSaveEnabled)
            put("vaultLockTimeoutMinutes", settings.vaultLockTimeoutMinutes)
            put("appLanguage", settings.appLanguage)
            put("fileNamingPattern", settings.fileNamingPattern)
        }

        val foldersArr = JSONArray()
        folders.forEach { folder ->
            foldersArr.put(
                JSONObject().apply {
                    put("name", folder.name)
                }
            )
        }

        val docsArr = JSONArray()
        val backedUpFiles = mutableListOf<Pair<String, File>>()
        var accumulatedBytes = 0L

        for (doc in docs) {
            val file = File(doc.filePath)
            val entryFileName = "${doc.id}_${container.fileManager.sanitizeFileName(doc.name)}"
            val included = file.exists() && file.isFile && (accumulatedBytes + file.length() <= MAX_BACKUP_DOCS_BYTES)
            if (included) {
                backedUpFiles.add(entryFileName to file)
                accumulatedBytes += file.length()
            }
            docsArr.put(
                JSONObject().apply {
                    put("name", doc.name)
                    put("entryFileName", if (included) entryFileName else "")
                    put("mimeType", doc.mimeType)
                    put("category", doc.category)
                    put("tagsCsv", doc.tagsCsv)
                    put("isFavorite", doc.isFavorite)
                }
            )
        }

        val metadataJson = JSONObject().apply {
            put("app", "SF PDF Tools")
            put("backupVersion", 1)
            put("createdAt", System.currentTimeMillis())
            put("folders", foldersArr)
            put("documents", docsArr)
        }

        val outStream = context.contentResolver.openOutputStream(targetUri)
            ?: throw IllegalStateException("Could not open backup destination.")

        ZipOutputStream(BufferedOutputStream(outStream)).use { zos ->
            writeStringEntry(zos, "settings.json", settingsJson.toString(2))
            writeStringEntry(zos, "library_metadata.json", metadataJson.toString(2))

            val buf = ByteArray(32 * 1024)
            for ((entryName, file) in backedUpFiles) {
                zos.putNextEntry(ZipEntry("documents/$entryName"))
                FileInputStream(file).use { fis ->
                    var read = fis.read(buf)
                    while (read > 0) {
                        zos.write(buf, 0, read)
                        read = fis.read(buf)
                    }
                }
                zos.closeEntry()
            }
            zos.flush()
        }

        BackupSummary(
            documentCount = backedUpFiles.size,
            folderCount = folders.size,
            archivedBytes = accumulatedBytes
        )
    }

    suspend fun restoreLocalBackupZip(
        context: Context,
        container: SfEditorContainer,
        sourceUri: Uri
    ): RestoreSummary = withContext(Dispatchers.IO) {
        val inStream = context.contentResolver.openInputStream(sourceUri)
            ?: throw IllegalStateException("Could not read selected backup archive.")

        var settingsJsonStr: String? = null
        var metadataJsonStr: String? = null
        val restoredFilesByEntry = mutableMapOf<String, File>()

        val tempExtractDir = File(container.fileManager.tempDir, "restore_${System.currentTimeMillis()}").apply {
            mkdirs()
        }
        val canonicalBase = tempExtractDir.canonicalPath + File.separator

        try {
            ZipInputStream(BufferedInputStream(inStream)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!entry.isDirectory) {
                        when {
                            name == "settings.json" -> {
                                settingsJsonStr = readEntryBytes(zis).toString(Charsets.UTF_8)
                            }
                            name == "library_metadata.json" -> {
                                metadataJsonStr = readEntryBytes(zis).toString(Charsets.UTF_8)
                            }
                            name.startsWith("documents/") -> {
                                val leaf = name.removePrefix("documents/").substringAfterLast('/')
                                if (leaf.isNotBlank()) {
                                    val dest = File(tempExtractDir, container.fileManager.sanitizeFileName(leaf))
                                    if (dest.canonicalPath.startsWith(canonicalBase)) {
                                        FileOutputStream(dest).use { fos ->
                                            val buf = ByteArray(32 * 1024)
                                            var r = zis.read(buf)
                                            while (r > 0) {
                                                fos.write(buf, 0, r)
                                                r = zis.read(buf)
                                            }
                                            fos.flush()
                                        }
                                        restoredFilesByEntry[leaf] = dest
                                    }
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            var restoredSettings = false
            settingsJsonStr?.let { raw ->
                runCatching {
                    val obj = JSONObject(raw)
                    obj.optString("themeMode").takeIf { it.isNotBlank() }?.let {
                        runCatching { ThemeMode.valueOf(it) }.getOrNull()?.let { m ->
                            container.preferences.setThemeMode(m)
                        }
                    }
                    obj.optString("defaultScanFilter").takeIf { it.isNotBlank() }?.let {
                        container.preferences.setDefaultScanFilter(it)
                    }
                    if (obj.has("isGridView")) container.preferences.setGridView(obj.optBoolean("isGridView"))
                    obj.optString("defaultSaveLocation").takeIf { it.isNotBlank() }?.let {
                        runCatching { DefaultSaveLocation.valueOf(it) }.getOrNull()?.let { loc ->
                            container.preferences.setDefaultSaveLocation(loc)
                        }
                    }
                    obj.optString("defaultExportFormat").takeIf { it.isNotBlank() }?.let {
                        container.preferences.setDefaultExportFormat(it)
                    }
                    obj.optString("defaultCompressionLevel").takeIf { it.isNotBlank() }?.let {
                        runCatching { CompressionLevelPref.valueOf(it) }.getOrNull()?.let { lvl ->
                            container.preferences.setDefaultCompressionLevel(lvl)
                        }
                    }
                    if (obj.has("isAutoSaveEnabled")) {
                        container.preferences.setAutoSaveEnabled(obj.optBoolean("isAutoSaveEnabled", true))
                    }
                    if (obj.has("vaultLockTimeoutMinutes")) {
                        container.preferences.setVaultLockTimeoutMinutes(obj.optInt("vaultLockTimeoutMinutes", 1))
                    }
                    obj.optString("appLanguage").takeIf { it.isNotBlank() }?.let {
                        container.preferences.setAppLanguage(it)
                    }
                    obj.optString("fileNamingPattern").takeIf { it.isNotBlank() }?.let {
                        container.preferences.setFileNamingPattern(it)
                    }
                    restoredSettings = true
                }
            }

            var restoredFolders = 0
            var restoredDocs = 0
            metadataJsonStr?.let { raw ->
                val meta = JSONObject(raw)
                val existingFolderNames = container.repository.allFolders.first()
                    .map { it.name.lowercase(Locale.US) }.toMutableSet()
                val foldersArr = meta.optJSONArray("folders") ?: JSONArray()
                for (i in 0 until foldersArr.length()) {
                    val fname = foldersArr.optJSONObject(i)?.optString("name")?.trim().orEmpty()
                    if (fname.isNotBlank() && fname.lowercase(Locale.US) !in existingFolderNames) {
                        container.repository.createFolder(fname)
                        existingFolderNames.add(fname.lowercase(Locale.US))
                        restoredFolders++
                    }
                }

                val existingDocNames = container.database.documentDao().getAllPublicDocumentsOnce()
                    .map { it.name.lowercase(Locale.US) }.toMutableSet()
                val docsArr = meta.optJSONArray("documents") ?: JSONArray()
                for (i in 0 until docsArr.length()) {
                    val dObj = docsArr.optJSONObject(i) ?: continue
                    val origName = dObj.optString("name").trim()
                    val entryFileName = dObj.optString("entryFileName").trim()
                    if (origName.isBlank() || entryFileName.isBlank()) continue
                    if (origName.lowercase(Locale.US) in existingDocNames) continue
                    val extracted = restoredFilesByEntry[entryFileName] ?: continue
                    if (!extracted.exists() || extracted.length() <= 0L) continue

                    val ext = origName.substringAfterLast('.', "pdf").lowercase(Locale.US)
                    val destFile = container.fileManager.createUniqueFile(
                        container.fileManager.documentsDir,
                        origName.substringBeforeLast('.'),
                        ext
                    )
                    extracted.copyTo(destFile, overwrite = true)
                    val tags = dObj.optString("tagsCsv")
                        .split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    val saved = container.repository.registerLocalFile(
                        file = destFile,
                        displayName = origName,
                        mimeType = dObj.optString("mimeType").ifBlank { container.fileManager.guessMimeType(ext) },
                        categoryOverride = dObj.optString("category").ifBlank { null },
                        tagsOverride = tags,
                        activityAction = "Restored"
                    )
                    if (dObj.optBoolean("isFavorite", false)) {
                        container.repository.toggleFavorite(saved)
                    }
                    existingDocNames.add(origName.lowercase(Locale.US))
                    restoredDocs++
                }
            }

            if (!restoredSettings && restoredFolders == 0 && restoredDocs == 0) {
                throw IllegalArgumentException("Selected archive does not contain a valid SF PDF Tools backup.")
            }

            RestoreSummary(
                restoredSettings = restoredSettings,
                restoredFolders = restoredFolders,
                restoredDocuments = restoredDocs
            )
        } finally {
            runCatching { tempExtractDir.deleteRecursively() }
        }
    }

    fun inspectPermissions(context: Context, container: SfEditorContainer): PermissionStatusSnapshot {
        val camGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        val bio = container.pinBiometricManager.getBiometricAvailability()
        return PermissionStatusSnapshot(
            cameraGranted = camGranted,
            biometricAvailability = bio,
            storageSafReady = true
        )
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openSystemSecuritySettings(context: Context) {
        val intent = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    private fun writeStringEntry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun readEntryBytes(zis: ZipInputStream): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var r = zis.read(buf)
        while (r > 0) {
            baos.write(buf, 0, r)
            r = zis.read(buf)
        }
        return baos.toByteArray()
    }
}
