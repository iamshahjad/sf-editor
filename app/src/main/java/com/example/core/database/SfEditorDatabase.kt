package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DocumentEntity::class,
        FolderEntity::class,
        BookmarkEntity::class,
        SignatureEntity::class,
        OcrHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SfEditorDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
    abstract fun folderDao(): FolderDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun signatureDao(): SignatureDao
    abstract fun ocrHistoryDao(): OcrHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: SfEditorDatabase? = null

        fun getInstance(context: Context): SfEditorDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SfEditorDatabase::class.java,
                    "sf_editor_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
