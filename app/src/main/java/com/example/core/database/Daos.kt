package com.example.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents WHERE isEncryptedVault = 0 AND isTrashed = 0 ORDER BY updatedAt DESC")
    fun getAllPublicDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isEncryptedVault = 0 AND isTrashed = 0 ORDER BY updatedAt DESC")
    suspend fun getAllPublicDocumentsOnce(): List<DocumentEntity>

    @Query("SELECT * FROM documents WHERE isEncryptedVault = 1 AND isTrashed = 0 ORDER BY updatedAt DESC")
    fun getVaultDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isEncryptedVault = 0 AND isTrashed = 0 AND lastOpenedAt > 0 ORDER BY lastOpenedAt DESC LIMIT 15")
    fun getRecentDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isEncryptedVault = 0 AND isTrashed = 0 AND isFavorite = 1 ORDER BY updatedAt DESC")
    fun getFavoriteDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isTrashed = 1 ORDER BY deletedAt DESC")
    fun getTrashedDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE isTrashed = 1 ORDER BY deletedAt DESC")
    suspend fun getTrashedDocumentsOnce(): List<DocumentEntity>

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    suspend fun getDocumentById(id: Long): DocumentEntity?

    @Query(
        "SELECT * FROM documents WHERE isEncryptedVault = 0 AND isTrashed = 0 " +
            "AND (name LIKE '%' || :query || '%' OR category LIKE '%' || :query || '%' OR tagsCsv LIKE '%' || :query || '%') " +
            "ORDER BY updatedAt DESC"
    )
    fun searchDocuments(query: String): Flow<List<DocumentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(doc: DocumentEntity): Long

    @Update
    suspend fun update(doc: DocumentEntity)

    @Query("UPDATE documents SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE documents SET lastOpenedAt = :timestamp, lastPageRead = :page WHERE id = :id")
    suspend fun updateReadingProgress(id: Long, timestamp: Long, page: Int)

    @Query("UPDATE documents SET folderId = :folderId, updatedAt = :timestamp WHERE id = :id")
    suspend fun moveToFolder(id: Long, folderId: Long?, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE documents SET folderId = :newParentId WHERE folderId = :deletedFolderId")
    suspend fun reassignFolderDocuments(deletedFolderId: Long, newParentId: Long?)

    @Query("UPDATE documents SET name = :newName, updatedAt = :timestamp WHERE id = :id")
    suspend fun rename(id: Long, newName: String, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE documents SET category = :category, tagsCsv = :tagsCsv, updatedAt = :timestamp WHERE id = :id")
    suspend fun updateCategoryAndTags(
        id: Long,
        category: String,
        tagsCsv: String,
        timestamp: Long = System.currentTimeMillis()
    )

    @Query("UPDATE documents SET sha256Hash = :hash WHERE id = :id")
    suspend fun updateHash(id: Long, hash: String)

    @Query("UPDATE documents SET isTrashed = 1, deletedAt = :deletedAt WHERE id = :id")
    suspend fun moveToTrash(id: Long, deletedAt: Long = System.currentTimeMillis())

    @Query("UPDATE documents SET isTrashed = 0, deletedAt = 0, updatedAt = :timestamp WHERE id = :id")
    suspend fun restoreFromTrash(id: Long, timestamp: Long = System.currentTimeMillis())

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY name ASC")
    fun getAllFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE id = :id LIMIT 1")
    suspend fun getFolderById(id: Long): FolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(folder: FolderEntity): Long

    @Query("UPDATE folders SET name = :newName WHERE id = :id")
    suspend fun rename(id: Long, newName: String)

    @Query("UPDATE folders SET parentFolderId = :newParentId WHERE parentFolderId = :deletedFolderId")
    suspend fun reassignChildFolders(deletedFolderId: Long, newParentId: Long?)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE documentId = :documentId ORDER BY pageIndex ASC")
    fun getBookmarksForDocument(documentId: Long): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM bookmarks WHERE documentId = :documentId AND pageIndex = :pageIndex")
    suspend fun deleteByDocumentAndPage(documentId: Long, pageIndex: Int)
}

@Dao
interface SignatureDao {
    @Query("SELECT * FROM signatures ORDER BY createdAt DESC")
    fun getAllSignatures(): Flow<List<SignatureEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(signature: SignatureEntity): Long

    @Query("DELETE FROM signatures WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface OcrHistoryDao {
    @Query("SELECT * FROM ocr_history ORDER BY createdAt DESC LIMIT 50")
    fun getAllHistory(): Flow<List<OcrHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: OcrHistoryEntity): Long

    @Query("DELETE FROM ocr_history WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface DocumentActivityDao {
    @Query("SELECT * FROM document_activity ORDER BY timestamp DESC LIMIT 100")
    fun getRecentActivities(): Flow<List<DocumentActivityEntity>>

    @Query("SELECT * FROM document_activity WHERE documentId = :documentId ORDER BY timestamp DESC LIMIT 40")
    fun getActivitiesForDocument(documentId: Long): Flow<List<DocumentActivityEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(activity: DocumentActivityEntity): Long

    @Query("DELETE FROM document_activity")
    suspend fun clearAll()
}
