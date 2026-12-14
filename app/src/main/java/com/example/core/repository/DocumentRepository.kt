package com.example.core.repository

import android.net.Uri
import com.example.core.database.BookmarkEntity
import com.example.core.database.DocumentActivityEntity
import com.example.core.database.DocumentEntity
import com.example.core.database.FolderEntity
import com.example.core.database.OcrHistoryEntity
import com.example.core.database.SfEditorDatabase
import com.example.core.database.SignatureEntity
import com.example.core.storage.DocumentFileManager
import com.example.security.KeystoreCryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

data class DuplicateFileGroup(
    val hashKey: String,
    val fileSizeBytes: Long,
    val documents: List<DocumentEntity>
) {
    val reclaimableBytes: Long get() = fileSizeBytes * (documents.size - 1).coerceAtLeast(0)
}

class DocumentRepository(
    private val db: SfEditorDatabase,
    private val fileManager: DocumentFileManager,
    private val cryptoManager: KeystoreCryptoManager
) {
    val allDocuments: Flow<List<DocumentEntity>> = db.documentDao().getAllPublicDocuments()
    val vaultDocuments: Flow<List<DocumentEntity>> = db.documentDao().getVaultDocuments()
    val recentDocuments: Flow<List<DocumentEntity>> = db.documentDao().getRecentDocuments()
    val favoriteDocuments: Flow<List<DocumentEntity>> = db.documentDao().getFavoriteDocuments()
    val trashedDocuments: Flow<List<DocumentEntity>> = db.documentDao().getTrashedDocuments()
    val allFolders: Flow<List<FolderEntity>> = db.folderDao().getAllFolders()
    val allSignatures: Flow<List<SignatureEntity>> = db.signatureDao().getAllSignatures()
    val ocrHistory: Flow<List<OcrHistoryEntity>> = db.ocrHistoryDao().getAllHistory()
    val recentActivities: Flow<List<DocumentActivityEntity>> = db.documentActivityDao().getRecentActivities()

    fun searchDocuments(query: String): Flow<List<DocumentEntity>> =
        db.documentDao().searchDocuments(query)

    fun getBookmarks(documentId: Long): Flow<List<BookmarkEntity>> =
        db.bookmarkDao().getBookmarksForDocument(documentId)

    fun getActivitiesForDocument(documentId: Long): Flow<List<DocumentActivityEntity>> =
        db.documentActivityDao().getActivitiesForDocument(documentId)

    suspend fun getDocumentById(id: Long): DocumentEntity? =
        db.documentDao().getDocumentById(id)

    suspend fun logActivity(
        documentId: Long,
        documentName: String,
        action: String,
        details: String = ""
    ) = withContext(Dispatchers.IO) {
        runCatching {
            db.documentActivityDao().insert(
                DocumentActivityEntity(
                    documentId = documentId,
                    documentName = documentName,
                    action = action,
                    details = details,
                    timestamp = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun clearActivityHistory() = withContext(Dispatchers.IO) {
        db.documentActivityDao().clearAll()
    }

    suspend fun registerLocalFile(
        file: File,
        displayName: String = file.name,
        mimeType: String = fileManager.guessMimeType(file.extension),
        pageCount: Int? = null,
        folderId: Long? = null,
        isEncryptedVault: Boolean = false,
        categoryOverride: String? = null,
        tagsOverride: List<String>? = null,
        activityAction: String = "Saved"
    ): DocumentEntity = withContext(Dispatchers.IO) {
        val pages = pageCount ?: if (file.extension.equals("pdf", ignoreCase = true) && !isEncryptedVault) {
            fileManager.countPdfPagesSafe(file)
        } else 1
        val now = System.currentTimeMillis()
        val detectedCat = categoryOverride?.takeIf { it.isNotBlank() }
            ?: SmartDocumentCategorizer.detectCategory(displayName)
        val detectedTags = tagsOverride ?: SmartDocumentCategorizer.suggestTags(displayName)
        val hash = computeSha256Safe(file)

        val entity = DocumentEntity(
            name = displayName,
            filePath = file.absolutePath,
            mimeType = mimeType,
            fileSizeBytes = file.length(),
            pageCount = pages,
            folderId = folderId,
            isEncryptedVault = isEncryptedVault,
            createdAt = now,
            updatedAt = now,
            lastOpenedAt = now,
            category = detectedCat,
            tagsCsv = detectedTags.joinToString(", "),
            sha256Hash = hash
        )
        val newId = db.documentDao().insert(entity)
        val saved = entity.copy(id = newId)
        logActivity(newId, displayName, activityAction, "$detectedCat • ${DocumentFileManager.formatFileSize(saved.fileSizeBytes)}")
        saved
    }

    suspend fun importFromSafUri(uri: Uri, folderId: Long? = null): DocumentEntity {
        val imported = fileManager.importUriToDocuments(uri)
        return registerLocalFile(
            file = imported.file,
            displayName = imported.displayName,
            mimeType = imported.mimeType,
            pageCount = imported.pageCount,
            folderId = folderId,
            activityAction = "Imported"
        )
    }

    suspend fun recordDocumentOpened(documentId: Long, pageIndex: Int = 0) {
        db.documentDao().updateReadingProgress(documentId, System.currentTimeMillis(), pageIndex)
        val doc = db.documentDao().getDocumentById(documentId)
        if (doc != null && pageIndex == 0) {
            logActivity(doc.id, doc.name, "Viewed", "Opened in reader")
        }
    }

    suspend fun toggleFavorite(doc: DocumentEntity) {
        val next = !doc.isFavorite
        db.documentDao().setFavorite(doc.id, next)
        logActivity(doc.id, doc.name, if (next) "Favorited" else "Unfavorited")
    }

    suspend fun renameDocument(doc: DocumentEntity, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = fileManager.sanitizeFileName(newName)
        val ext = doc.name.substringAfterLast('.', "")
        val finalName = if (ext.isNotEmpty() && !trimmed.endsWith(".$ext", ignoreCase = true)) {
            "$trimmed.$ext"
        } else trimmed
        db.documentDao().rename(doc.id, finalName)
        logActivity(doc.id, finalName, "Renamed", "From ${doc.name}")
    }

    suspend fun updateCategoryAndTags(doc: DocumentEntity, category: String, tags: List<String>) =
        withContext(Dispatchers.IO) {
            val cleanCat = category.ifBlank { SmartDocumentCategory.GENERAL.label }
            val cleanTagsCsv = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(", ")
            db.documentDao().updateCategoryAndTags(doc.id, cleanCat, cleanTagsCsv)
            logActivity(doc.id, doc.name, "Categorized", "$cleanCat${if (cleanTagsCsv.isNotEmpty()) " • $cleanTagsCsv" else ""}")
        }

    suspend fun smartAutoCategorizeAll(): Int = withContext(Dispatchers.IO) {
        val docs = db.documentDao().getAllPublicDocumentsOnce()
        var updatedCount = 0
        for (doc in docs) {
            val detected = SmartDocumentCategorizer.detectCategory(doc.name)
            val suggestedTags = (doc.parsedTags() + SmartDocumentCategorizer.suggestTags(doc.name)).distinct()
            val newTagsCsv = suggestedTags.joinToString(", ")
            if (detected != doc.category || newTagsCsv != doc.tagsCsv) {
                db.documentDao().updateCategoryAndTags(doc.id, detected, newTagsCsv)
                updatedCount++
            }
        }
        updatedCount
    }

    suspend fun findDuplicateGroups(): List<DuplicateFileGroup> = withContext(Dispatchers.IO) {
        val docs = db.documentDao().getAllPublicDocumentsOnce()
        val hashedDocs = mutableListOf<DocumentEntity>()
        for (doc in docs) {
            val file = File(doc.filePath)
            if (!file.exists() || file.length() <= 0L) continue
            val hash = if (doc.sha256Hash.isNotBlank()) {
                doc.sha256Hash
            } else {
                val computed = computeSha256Safe(file)
                if (computed.isNotBlank()) db.documentDao().updateHash(doc.id, computed)
                computed
            }
            if (hash.isNotBlank()) {
                hashedDocs.add(doc.copy(sha256Hash = hash, fileSizeBytes = file.length()))
            }
        }
        hashedDocs
            .groupBy { "${it.sha256Hash}_${it.fileSizeBytes}" }
            .values
            .filter { it.size >= 2 }
            .map { group ->
                val sorted = group.sortedByDescending { it.updatedAt }
                DuplicateFileGroup(
                    hashKey = sorted.first().sha256Hash,
                    fileSizeBytes = sorted.first().fileSizeBytes,
                    documents = sorted
                )
            }
            .sortedByDescending { it.reclaimableBytes }
    }

    suspend fun copyDocument(doc: DocumentEntity): DocumentEntity = withContext(Dispatchers.IO) {
        val source = File(doc.filePath)
        require(source.exists()) { "Original file not found." }
        val ext = source.extension.ifBlank { "pdf" }
        val dest = fileManager.createUniqueFile(
            fileManager.documentsDir,
            "${doc.name.substringBeforeLast('.')}_Copy",
            ext
        )
        source.copyTo(dest, overwrite = false)
        registerLocalFile(
            file = dest,
            displayName = dest.name,
            mimeType = doc.mimeType,
            pageCount = doc.pageCount,
            folderId = doc.folderId,
            categoryOverride = doc.category,
            tagsOverride = doc.parsedTags(),
            activityAction = "Duplicated"
        )
    }

    suspend fun moveDocumentToFolder(docId: Long, folderId: Long?) {
        db.documentDao().moveToFolder(docId, folderId)
        val doc = db.documentDao().getDocumentById(docId)
        val folderName = folderId?.let { db.folderDao().getFolderById(it)?.name } ?: "Root"
        if (doc != null) {
            logActivity(doc.id, doc.name, "Moved", "To folder: $folderName")
        }
    }

    suspend fun moveToTrash(doc: DocumentEntity) = withContext(Dispatchers.IO) {
        db.documentDao().moveToTrash(doc.id, System.currentTimeMillis())
        logActivity(doc.id, doc.name, "Moved to Trash", "Can be recovered from Recently Deleted")
    }

    suspend fun restoreFromTrash(doc: DocumentEntity) = withContext(Dispatchers.IO) {
        db.documentDao().restoreFromTrash(doc.id, System.currentTimeMillis())
        logActivity(doc.id, doc.name, "Restored", "Recovered from Recently Deleted")
    }

    suspend fun permanentlyDeleteDocument(doc: DocumentEntity) = withContext(Dispatchers.IO) {
        runCatching { File(doc.filePath).delete() }
        db.documentDao().deleteById(doc.id)
        logActivity(doc.id, doc.name, "Deleted Permanently")
    }

    suspend fun emptyTrash(): Int = withContext(Dispatchers.IO) {
        val trashed = db.documentDao().getTrashedDocumentsOnce()
        trashed.forEach { doc ->
            runCatching { File(doc.filePath).delete() }
            db.documentDao().deleteById(doc.id)
        }
        trashed.size
    }

    suspend fun deleteDocument(doc: DocumentEntity) = permanentlyDeleteDocument(doc)

    suspend fun moveDocumentToEncryptedVault(doc: DocumentEntity): DocumentEntity =
        withContext(Dispatchers.IO) {
            val source = File(doc.filePath)
            require(source.exists()) { "Source file missing." }
            val encryptedFile = fileManager.createUniqueFile(
                fileManager.vaultDir,
                doc.name.substringBeforeLast('.'),
                "sfvault"
            )
            cryptoManager.encryptFile(source, encryptedFile)
            source.delete()
            val updated = doc.copy(
                filePath = encryptedFile.absolutePath,
                fileSizeBytes = encryptedFile.length(),
                isEncryptedVault = true,
                folderId = null,
                updatedAt = System.currentTimeMillis()
            )
            db.documentDao().update(updated)
            logActivity(updated.id, updated.name, "Locked in Vault", "AES-256-GCM encrypted")
            updated
        }

    suspend fun decryptVaultDocumentToTemp(doc: DocumentEntity): File =
        withContext(Dispatchers.IO) {
            val encryptedFile = File(doc.filePath)
            require(encryptedFile.exists()) { "Encrypted vault file missing." }
            val ext = doc.name.substringAfterLast('.', "pdf")
            val tempOut = fileManager.createUniqueFile(
                fileManager.tempDir,
                "vault_preview_${doc.id}",
                ext
            )
            cryptoManager.decryptFile(encryptedFile, tempOut)
            tempOut
        }

    suspend fun restoreDocumentFromVault(doc: DocumentEntity): DocumentEntity =
        withContext(Dispatchers.IO) {
            val encryptedFile = File(doc.filePath)
            require(encryptedFile.exists()) { "Encrypted vault file missing." }
            val ext = doc.name.substringAfterLast('.', "pdf")
            val restoredFile = fileManager.createUniqueFile(
                fileManager.documentsDir,
                doc.name.substringBeforeLast('.'),
                ext
            )
            cryptoManager.decryptFile(encryptedFile, restoredFile)
            encryptedFile.delete()
            val updated = doc.copy(
                filePath = restoredFile.absolutePath,
                fileSizeBytes = restoredFile.length(),
                isEncryptedVault = false,
                sha256Hash = computeSha256Safe(restoredFile),
                updatedAt = System.currentTimeMillis()
            )
            db.documentDao().update(updated)
            logActivity(updated.id, updated.name, "Unlocked from Vault")
            updated
        }

    suspend fun createFolder(name: String, parentFolderId: Long? = null): Long {
        return db.folderDao().insert(FolderEntity(name = name.trim(), parentFolderId = parentFolderId))
    }

    suspend fun renameFolder(folderId: Long, newName: String) {
        db.folderDao().rename(folderId, newName.trim())
    }

    suspend fun deleteFolder(folderId: Long) = withContext(Dispatchers.IO) {
        val folder = db.folderDao().getFolderById(folderId)
        val parentId = folder?.parentFolderId
        db.documentDao().reassignFolderDocuments(folderId, parentId)
        db.folderDao().reassignChildFolders(folderId, parentId)
        db.folderDao().deleteById(folderId)
    }

    suspend fun toggleBookmark(documentId: Long, pageIndex: Int, currentlyBookmarked: Boolean) {
        if (currentlyBookmarked) {
            db.bookmarkDao().deleteByDocumentAndPage(documentId, pageIndex)
        } else {
            db.bookmarkDao().insert(
                BookmarkEntity(
                    documentId = documentId,
                    pageIndex = pageIndex,
                    label = "Page ${pageIndex + 1}"
                )
            )
        }
    }

    suspend fun saveSignature(name: String, file: File): Long {
        return db.signatureDao().insert(SignatureEntity(name = name, imagePath = file.absolutePath))
    }

    suspend fun deleteSignature(sig: SignatureEntity) = withContext(Dispatchers.IO) {
        runCatching { File(sig.imagePath).delete() }
        db.signatureDao().deleteById(sig.id)
    }

    suspend fun saveOcrHistory(title: String, language: String, text: String): Long {
        return db.ocrHistoryDao().insert(
            OcrHistoryEntity(title = title, language = language, extractedText = text)
        )
    }

    suspend fun deleteOcrHistory(id: Long) {
        db.ocrHistoryDao().deleteById(id)
    }

    private fun computeSha256Safe(file: File): String {
        if (!file.exists() || !file.isFile) return ""
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { fis ->
                val buf = ByteArray(16 * 1024)
                var read = fis.read(buf)
                while (read > 0) {
                    digest.update(buf, 0, read)
                    read = fis.read(buf)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrDefault("")
    }
}
