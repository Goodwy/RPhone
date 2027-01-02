package dev.goodwy.rphone.feature

import android.app.Application
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import dev.goodwy.core.modal.data.RecordingItem

object AppFeatures {
    val isCallRecorderAvailable: Boolean = false

    fun init(application: Application) {
        try {
        } catch (_: Throwable) {}
    }

    fun onCallAnswered(
        context: Context,
        phoneNumber: String? = null,
        direction: String = "CALL",
    ) {}

    fun onCallDisconnected(context: Context) {}

    fun updateMultiCall(context: Context, number2: String, isMerged: Boolean) {}

    fun toggleManualRecording(context: Context, isCurrentlyRecording: Boolean = false) {}

    fun openRecorderMainActivity(context: Context) {}

    fun syncCallRecordingComponentGuard(context: Context) {}

    // Recorder notifications preferences
    fun isRecordingNotificationsEnabled(context: Context): Boolean = false
    fun setRecordingNotificationsEnabled(context: Context, enabled: Boolean) = {}
    fun isPostRecordingNotificationEnabled(context: Context): Boolean = false
    fun setPostRecordingNotificationEnabled(context: Context, enabled: Boolean) = {}
    fun isShowToastsEnabled(context: Context): Boolean = false
    fun setShowToastsEnabled(context: Context, enabled: Boolean) = {}

    fun getPrivateStorageDir(context: Context): java.io.File {
        val dir = java.io.File(context.filesDir, "recordings")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getPrivateStorageAuthority(context: Context): String = "${context.packageName}.provider"

    fun getRecordingFolderUri(context: Context): android.net.Uri? = null

    fun ensurePrivateStorageMode(context: Context) {}

    @Composable
    fun rememberRecordings(): State<List<RecordingItem>> {
        return remember { mutableStateOf(emptyList()) }
    }
}
