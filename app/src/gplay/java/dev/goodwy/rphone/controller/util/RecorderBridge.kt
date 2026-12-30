package dev.goodwy.rphone.controller.util

import android.content.Context
import android.net.Uri
import dev.goodwy.rphone.feature.AppFeatures
import java.io.File

object RecorderBridge {
    val isAvailable get() = AppFeatures.isCallRecorderAvailable
    fun privateDir(ctx: Context): File = File(ctx.filesDir, "recordings").apply { if (!exists()) mkdirs() }
    fun authority(ctx: Context): String = "${ctx.packageName}.provider"
    fun folderUri(ctx: Context): Uri? = null
    fun isSafFolderMode(ctx: Context): Boolean = false
    fun forcePrivateMode(ctx: Context) {}
}