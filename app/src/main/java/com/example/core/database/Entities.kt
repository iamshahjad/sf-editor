package com.example.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val filePath: String,
    val mimeType: String = "application/pdf",
    val fileSizeBytes: Long = 0L,
    val pageCount: Int = 1,
    val folderId: Long? = null,
    val isFavorite: Boolean = false,
    val isEncryptedVault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = 0L,
    val lastPageRead: Int = 0,
    val category: String = "General",
    val tagsCsv: String = "",
    val sha256Hash: String = "",
    val isTrashed: Boolean = false,
    val deletedAt: Long = 0L
) {
    fun parsedTags(): List<String> = tagsCsv
        .split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
}

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val parentFolderId: Long? = null
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val pageIndex: Int,
    val label: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "signatures")
data class SignatureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val imagePath: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ocr_history")
data class OcrHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val language: String,
    val extractedText: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "document_activity")
data class DocumentActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val documentId: Long,
    val documentName: String,
    val action: String,
    val details: String = "",
    val timestamp: Long = System.currentTimeMillis()
)
