package dev.goodwy.rphone.controller.util

import android.content.Context
import dev.goodwy.rphone.feature.AppFeatures

object RecorderBridge {
    val isAvailable get() = AppFeatures.isCallRecorderAvailable
    fun privateDir(ctx: Context) = AppFeatures.getPrivateStorageDir(ctx)
    fun authority(ctx: Context) = AppFeatures.getPrivateStorageAuthority(ctx)
    fun folderUri(ctx: Context) = AppFeatures.getRecordingFolderUri(ctx)
    fun isSafFolderMode(ctx: Context): Boolean =
        dev.goodwy.callrecorder.data.AppPreferences(ctx).getStorageMode()== dev.goodwy.callrecorder.data.AppPreferences.StorageMode.SAF_FOLDER
    fun forcePrivateMode(ctx: Context) {
        runCatching {
            dev.goodwy.callrecorder.data.AppPreferences(ctx)
                .setStorageMode(dev.goodwy.callrecorder.data.AppPreferences.StorageMode.PRIVATE)
        }
    }
}