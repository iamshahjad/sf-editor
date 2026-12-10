package com.example.core.repository

import android.net.Uri
import com.example.core.database.BookmarkEntity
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

class DocumentRepository(
    private val db: SfEditorDatabase,
    private val fileManager: DocumentFileManager,
    private val cryptoManager: KeystoreCryptoManager
) {
    val allDocuments: Flow<List<DocumentEntity>> = db.documentDao().getAllPublicDocuments()
    val vaultDocuments: Flow<List<DocumentEntity>> = db.documentDao().getVaultDocuments()
    val recentDocuments: Flow<List<DocumentEntity>> = db.documentDao().getRecentDocuments()
    val favoriteDocuments: Flow<List<DocumentEntity>> = db.documentDao().getFavoriteDocuments()
    val allFolders: Flow<List<FolderEntity>> = db.folderDao().getAllFolders()
    val allSignatures: Flow<List<SignatureEntity>> = db.signatureDao().getAllSignatures()
    val ocrHistory: Flow<List<OcrHistoryEntity>> = db.ocrHistoryDao().getAllHistory()

    fun searchDocuments(query: String): Flow<List<DocumentEntity>> =
        db.documentDao().searchDocuments(query)

    fun getBookmarks(documentId: Long): Flow<List<BookmarkEntity>> =
        db.bookmarkDao().getBookmarksForDocument(documentId)

    suspend fun getDocumentById(id: Long): DocumentEntity? =
        db.documentDao().getDocumentById(id)

    suspend fun registerLocalFile(
        file: File,
        displayName: String = file.name,
        mimeType: String = fileManager.guessMimeType(file.extension),
        pageCount: Int? = null,
        folderId: Long? = null,
        isEncryptedVault: Boolean = false
    ): DocumentEntity = withContext(Dispatchers.IO) {
        val pages = pageCount ?: if (file.extension.equals("pdf", ignoreCase = true) && !isEncryptedVault) {
            fileManager.countPdfPagesSafe(file)
        } else 1
        val now = System.currentTimeMillis()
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
            lastOpenedAt = now
        )
        val newId = db.documentDao().insert(entity)
        entity.copy(id = newId)
    }

    suspend fun importFromSafUri(uri: Uri, folderId: Long? = null): DocumentEntity {
        val imported = fileManager.importUriToDocuments(uri)
        return registerLocalFile(
            file = imported.file,
            displayName = imported.displayName,
            mimeType = imported.mimeType,
            pageCount = imported.pageCount,
            folderId = folderId
        )
    }

    suspend fun recordDocumentOpened(documentId: Long, pageIndex: Int = 0) {
        db.documentDao().updateReadingProgress(documentId, System.currentTimeMillis(), pageIndex)
    }

    suspend fun toggleFavorite(doc: DocumentEntity) {
        db.documentDao().setFavorite(doc.id, !doc.isFavorite)
    }

    suspend fun renameDocument(doc: DocumentEntity, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = fileManager.sanitizeFileName(newName)
        val ext = doc.name.substringAfterLast('.', "")
        val finalName = if (ext.isNotEmpty() && !trimmed.endsWith(".$ext", ignoreCase = true)) {
            "$trimmed.$ext"
        } else trimmed
        db.documentDao().rename(doc.id, finalName)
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
            folderId = doc.folderId
        )
    }

    suspend fun moveDocumentToFolder(docId: Long, folderId: Long?) {
        db.documentDao().moveToFolder(docId, folderId)
    }

    suspend fun deleteDocument(doc: DocumentEntity) = withContext(Dispatchers.IO) {
        runCatching { File(doc.filePath).delete() }
        db.documentDao().deleteById(doc.id)
    }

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
                updatedAt = System.currentTimeMillis()
            )
            db.documentDao().update(updated)
            updated
        }

    suspend fun createFolder(name: String): Long {
        return db.folderDao().insert(FolderEntity(name = name.trim()))
    }

    suspend fun deleteFolder(folderId: Long) {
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
}
