package dev.goodwy.rphone.feature

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.goodwy.callrecorder.data.AppPreferences
import dev.goodwy.callrecorder.onboarding.OnboardingSession
import dev.goodwy.callrecorder.services.call.CallRecordingComponentGuard
import dev.goodwy.callrecorder.services.call.CallSessionManager
import dev.goodwy.callrecorder.services.recording.RecordingForegroundService
import dev.goodwy.callrecorder.ui.viewmodels.HomeViewModel
import dev.goodwy.callrecorder.utils.AppLogger
import dev.goodwy.core.modal.data.RecordingItem

object AppFeatures {
    val isCallRecorderAvailable: Boolean = true

    fun init(application: Application) {
        try {
            AppLogger.init(application.applicationContext)
            OnboardingSession.skipped = false
            CallRecordingComponentGuard.sync(application.applicationContext)
        } catch (_: Throwable) {}
    }

    fun onCallAnswered(context: Context) {
        try {
            CallSessionManager.getInstance(context).notifyCallAnsweredInDialer()
        } catch (_: Throwable) {}
    }

    fun updateMultiCall(context: Context, number2: String, isMerged: Boolean) {
        try {
            CallSessionManager.getInstance(context).updateMultiCall(number2, isMerged)
        } catch (_: Throwable) {}
    }

    fun toggleManualRecording(context: Context, isCurrentlyRecording: Boolean = false) {
        try {
            val action = if (isCurrentlyRecording) {
                RecordingForegroundService.ACTION_STOP_RECORDING
            } else {
                RecordingForegroundService.ACTION_MANUAL_START
            }
            context.startService(Intent(context, RecordingForegroundService::class.java).setAction(action))
        } catch (_: Throwable) {}
    }

    fun openRecorderMainActivity(context: Context) {
        try {
            context.startActivity(Intent(context, dev.goodwy.callrecorder.MainActivity::class.java))
        } catch (_: Throwable) {}
    }

    fun syncCallRecordingComponentGuard(context: Context) {
        try {
            CallRecordingComponentGuard.sync(context)
        } catch (_: Throwable) {}
    }

    // Recorder notifications preferences
    fun isRecordingNotificationsEnabled(context: Context): Boolean = AppPreferences(context).isRecordingNotificationsEnabled()
    fun setRecordingNotificationsEnabled(context: Context, enabled: Boolean) = AppPreferences(context).setRecordingNotificationsEnabled(enabled)
    fun isPostRecordingNotificationEnabled(context: Context): Boolean = AppPreferences(context).isPostRecordingFileActionsNotificationEnabled()
    fun setPostRecordingNotificationEnabled(context: Context, enabled: Boolean) = AppPreferences(context).setPostRecordingFileActionsNotificationEnabled(enabled)
    fun isShowToastsEnabled(context: Context): Boolean = AppPreferences(context).isShowToastsEnabled()
    fun setShowToastsEnabled(context: Context, enabled: Boolean) = AppPreferences(context).setShowToastsEnabled(enabled)

    fun getPrivateStorageDir(context: Context): java.io.File =
        dev.goodwy.callrecorder.system.storage.SafHelper.getPrivateStorageDir(context)

    fun getPrivateStorageAuthority(context: Context): String =
        dev.goodwy.callrecorder.system.storage.SafHelper.getPrivateStorageAuthority(context)

    fun getRecordingFolderUri(context: Context): android.net.Uri? =
        AppPreferences(context).getRecordingFolderUri()

    fun ensurePrivateStorageMode(context: Context) {
        try {
            val prefs = AppPreferences(context)
            if (prefs.getStorageMode() == null) {
                prefs.setStorageMode(AppPreferences.StorageMode.PRIVATE)
            }
        } catch (_: Throwable) {}
    }

    @Composable
    fun rememberRecordings(): State<List<RecordingItem>> {
        val vm: HomeViewModel = viewModel()
        val rawState = vm.allRecordings.collectAsState()
        return androidx.compose.runtime.remember(rawState.value) {
            val list = rawState.value.map { item ->
                RecordingItem(
                    uri = item.uri,
                    displayName = item.displayName,
                    phoneNumber = item.phoneNumber,
                    contactName = item.contactName,
                    direction = item.direction,
                    date = item.date,
                    sizeBytes = item.sizeBytes,
                    durationMs = item.durationMs,
                    extension = item.extension,
                    isFavourite = item.isFavourite,
                    noteText = item.noteText,
                    contactId = item.contactId,
                    photoUri = item.photoUri,
                    secondPhoneNumber = item.secondPhoneNumber,
                    secondContactName = item.secondContactName,
                    secondPhotoUri = item.secondPhotoUri,
                    secondContactId = item.secondContactId,
                    isMultiCall = item.isMultiCall,
                    isMergedCall = item.isMergedCall
                )
            }
            androidx.compose.runtime.mutableStateOf(list)
        }
    }
}
