package com.example.core

import android.content.Context
import com.example.core.database.SfEditorDatabase
import com.example.core.preferences.AppPreferences
import com.example.core.repository.DocumentRepository
import com.example.core.storage.DocumentFileManager
import com.example.security.KeystoreCryptoManager
import com.example.security.PinBiometricManager
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class SfEditorContainer(context: Context) {
    val appContext: Context = context.applicationContext

    init {
        runCatching { PDFBoxResourceLoader.init(appContext) }
    }

    val database: SfEditorDatabase by lazy { SfEditorDatabase.getInstance(appContext) }
    val fileManager: DocumentFileManager by lazy { DocumentFileManager(appContext) }
    val preferences: AppPreferences by lazy { AppPreferences(appContext) }
    val cryptoManager: KeystoreCryptoManager by lazy { KeystoreCryptoManager() }
    val pinBiometricManager: PinBiometricManager by lazy { PinBiometricManager(appContext) }
    val repository: DocumentRepository by lazy {
        DocumentRepository(database, fileManager, cryptoManager)
    }

    companion object {
        @Volatile
        private var INSTANCE: SfEditorContainer? = null

        fun getInstance(context: Context): SfEditorContainer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SfEditorContainer(context).also { INSTANCE = it }
            }
        }
    }
}
