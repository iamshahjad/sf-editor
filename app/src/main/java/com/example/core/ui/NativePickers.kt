package com.example.core.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch

/**
 * Persists SAF read permission on a document URI when supported by the provider.
 * Silently ignores non-persistable URIs (e.g., temporary Photo Picker grants).
 */
fun Context.takePersistableReadPermissionSafe(uri: Uri) {
    runCatching {
        contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION
        )
    }
}

/**
 * Launches the native Android Photo Picker (ImageOnly), automatically falling back
 * to GetContent for image MIME types on devices where the system Photo Picker is unavailable.
 * Zero storage permissions required (Google Play compliant).
 */
@Composable
fun rememberSingleImagePicker(
    onImagePicked: (Uri) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val fallbackLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            context.takePersistableReadPermissionSafe(uri)
            onImagePicked(uri)
        }
    }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            context.takePersistableReadPermissionSafe(uri)
            onImagePicked(uri)
        }
    }

    return {
        if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
            try {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            } catch (_: ActivityNotFoundException) {
                fallbackLauncher.launch("image/*")
            }
        } else {
            fallbackLauncher.launch("image/*")
        }
    }
}

/**
 * Launches the native Android multi-image Photo Picker (ImageOnly), automatically falling back
 * to GetMultipleContents for image MIME types when the system Photo Picker is unavailable.
 */
@Composable
fun rememberMultiImagePicker(
    maxItems: Int = 30,
    onImagesPicked: (List<Uri>) -> Unit
): () -> Unit {
    val context = LocalContext.current
    val fallbackLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { context.takePersistableReadPermissionSafe(it) }
            onImagesPicked(uris)
        }
    }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = maxItems)
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { context.takePersistableReadPermissionSafe(it) }
            onImagesPicked(uris)
        }
    }

    return {
        if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)) {
            try {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            } catch (_: ActivityNotFoundException) {
                fallbackLauncher.launch("image/*")
            }
        } else {
            fallbackLauncher.launch("image/*")
        }
    }
}

/**
 * Launches the native Android SAF PDF picker and imports the chosen PDF into an app-managed local File.
 */
@Composable
fun rememberSinglePdfPicker(
    fileManager: com.example.core.storage.DocumentFileManager,
    onPicked: (java.io.File) -> Unit,
    onError: (String) -> Unit = {}
): () -> Unit {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            context.takePersistableReadPermissionSafe(uri)
            scope.launch {
                runCatching {
                    fileManager.importUriToDocuments(uri, "pdf").file
                }.onSuccess { imported ->
                    onPicked(imported)
                }.onFailure { err ->
                    onError(err.localizedMessage ?: "Unable to open selected PDF.")
                }
            }
        }
    }
    return {
        try {
            launcher.launch(arrayOf("application/pdf"))
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Unable to open PDF picker.")
        }
    }
}

