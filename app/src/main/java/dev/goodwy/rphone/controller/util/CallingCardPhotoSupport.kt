package dev.goodwy.rphone.controller.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File

/** Helpers for calling-card camera capture and direct Google Photos image picking. */
object CallingCardPhotoSupport {

    private const val CAPTURE_DIRECTORY = "calling_card_captures"
    private const val STALE_CAPTURE_MS = 24L * 60L * 60L * 1000L

    internal val GOOGLE_PHOTOS_PACKAGES = listOf(
        "com.google.android.apps.photos",
        "com.google.android.apps.photosgo"
    )

    internal data class GooglePhotosPickerSpec(
        val packageName: String,
        val action: String,
        val category: String? = null
    )

    data class CaptureTarget(val uri: Uri, val file: File)

    internal fun googlePhotosPickerSpecs(): List<GooglePhotosPickerSpec> =
        GOOGLE_PHOTOS_PACKAGES.flatMap { packageName ->
            listOf(
                GooglePhotosPickerSpec(
                    packageName = packageName,
                    action = Intent.ACTION_PICK
                ),
                GooglePhotosPickerSpec(
                    packageName = packageName,
                    action = Intent.ACTION_GET_CONTENT,
                    category = Intent.CATEGORY_OPENABLE
                )
            )
        }

    internal fun filterResolvableGooglePhotosSpecs(
        canResolve: (GooglePhotosPickerSpec) -> Boolean
    ): List<GooglePhotosPickerSpec> = googlePhotosPickerSpecs().filter(canResolve)

    /**
     * Resolves candidate [Intent]s that open an installed Google Photos app's image picker,
     * ordered by package and action preference.
     */
    fun resolveGooglePhotosPickerIntents(context: Context): List<Intent> {
        val packageManager = context.packageManager
        return filterResolvableGooglePhotosSpecs { spec ->
            val intent = buildGooglePhotosIntent(spec)
            runCatching { intent.resolveActivity(packageManager) != null }.getOrDefault(false)
        }.map(::buildGooglePhotosIntent)
    }

    /** Extracts a picked image [Uri] from a successful picker activity result. */
    fun extractPickedImageUri(resultCode: Int, data: Intent?): Uri? {
        if (resultCode != Activity.RESULT_OK || data == null) return null
        return data.data ?: data.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
    }

    private fun buildGooglePhotosIntent(spec: GooglePhotosPickerSpec): Intent =
        Intent(spec.action).apply {
            type = "image/*"
            spec.category?.let { addCategory(it) }
            setPackage(spec.packageName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    fun isCameraAvailable(context: Context): Boolean {
        return try {
            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            intent.resolveActivity(context.packageManager) != null
        } catch (e: Exception) {
            false
        }
    }

    /** Deletes all capture files in cache except the optional active URI. */
    fun pruneAllCapturesExcept(context: Context, activeUri: Uri? = null) {
        runCatching {
            val directory = File(context.cacheDir, CAPTURE_DIRECTORY)
            if (!directory.exists()) return
            val activePath = activeUri?.let { captureFile(context, it)?.absolutePath }
            directory.listFiles()?.forEach { file ->
                if (file.isFile && file.absolutePath != activePath) {
                    file.delete()
                }
            }
        }
    }

    fun createCaptureTarget(context: Context): CaptureTarget? {
        return try {
            val directory = File(context.cacheDir, CAPTURE_DIRECTORY)
            if (!directory.exists() && !directory.mkdirs()) return null

            // Deleting files from previous unfinished sessions
            pruneAllCapturesExcept(context)

            pruneOldCaptures(directory)
            val file = File.createTempFile("capture_", ".jpg", directory)
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                file
            )
            CaptureTarget(uri, file)
        } catch (e: Exception) {
            null
        }
    }

    fun discard(target: CaptureTarget?) {
        if (target == null) return
        runCatching { target.file.delete() }
    }

    /** Deletes a pending capture file inside the app capture directory. */
    fun deleteCaptureUri(context: Context, uriString: String?) {
        if (uriString.isNullOrBlank()) return
        deleteIfCapture(context, uriString)
    }

    /** Removes a draft capture file when replaced or discarded; saved images are untouched. */
    fun deleteIfCapture(context: Context, uriString: String?) {
        if (uriString.isNullOrBlank()) return
        val uri = try {
            Uri.parse(uriString)
        } catch (e: Exception) {
            return
        }
        val file = captureFile(context, uri) ?: return
        runCatching { file.delete() }
    }

    fun isReadable(context: Context, uri: Uri): Boolean {
        return try {
            val descriptor = context.contentResolver.openAssetFileDescriptor(uri, "r")
            if (descriptor != null) {
                descriptor.use { }
                true
            } else {
                context.contentResolver.openInputStream(uri)?.use { true } ?: false
            }
        } catch (e: Exception) {
            false
        }
    }

    /** Verifies that the FileProvider capture URI points to a non-empty readable file. */
    fun isCaptureReadable(context: Context, uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        val uri = try {
            Uri.parse(uriString)
        } catch (e: Exception) {
            return false
        }
        val file = captureFile(context, uri) ?: return false
        return file.exists() && file.length() > 0L && isReadable(context, uri)
    }

    private fun captureFile(context: Context, uri: Uri): File? {
        if (uri.authority != "${context.packageName}.provider") return null
        val path = uri.path ?: return null
        val prefix = "/cache/$CAPTURE_DIRECTORY/"
        if (!path.startsWith(prefix)) return null
        val name = path.removePrefix(prefix)
        if (name.isEmpty() || name.contains('/')) return null
        return File(File(context.cacheDir, CAPTURE_DIRECTORY), name)
    }

    private fun pruneOldCaptures(directory: File) {
        val cutoff = System.currentTimeMillis() - STALE_CAPTURE_MS
        runCatching {
            directory.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < cutoff) file.delete()
            }
        }
    }
}
