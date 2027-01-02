/*
 * AudioRecord DSP Call Recording Subsystem (GitHub & RuStore Flavors Only)
 *
 * Copyright (C) 2024–2027 Goodwy
 *
 * This file is part of Rill Phone (GitHub and RuStore distribution builds ONLY).
 * It is excluded from Google Play, F-Droid, and IzzyOnDroid builds due to
 * AccessibilityService distribution policies.
 *
 * Rill Phone is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Rill Phone is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Rill Phone. If not, see <https://www.gnu.org/licenses/>.
 */

package dev.goodwy.rphone.recorder

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore

data class DspRecordingFile(
    val uri: Uri,
    val displayName: String,
    val dateAddedSeconds: Long,
    val durationMs: Long,
    val sizeBytes: Long,
    val relativePath: String,
)

/**
 * Queries and manages `.m4a` call recordings saved by [CallAudioEngine] in `MediaStore`
 * (`Recordings/Call` on API 31+, `Music/CallRecordings` on API 29–30).
 */
object DspRecordingsRepository {

    fun listRecordings(context: Context): List<DspRecordingFile> {
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.RELATIVE_PATH,
        )

        val recordingsPath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            "${Environment.DIRECTORY_RECORDINGS}/Call/"
        } else {
            "${Environment.DIRECTORY_MUSIC}/CallRecordings/"
        }
        val fallbackPath = "${Environment.DIRECTORY_MUSIC}/CallRecordings/"

        val selection = "${MediaStore.Audio.Media.IS_PENDING} = 0 AND " +
            "(${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ? OR ${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?)"
        val selectionArgs = arrayOf("$recordingsPath%", "$fallbackPath%")
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        val results = mutableListOf<DspRecordingFile>()
        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val pathCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.RELATIVE_PATH)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(collection, id)
                    results += DspRecordingFile(
                        uri = uri,
                        displayName = cursor.getString(nameCol) ?: "Call_$id.m4a",
                        dateAddedSeconds = cursor.getLong(dateCol),
                        durationMs = cursor.getLong(durCol),
                        sizeBytes = cursor.getLong(sizeCol),
                        relativePath = cursor.getString(pathCol) ?: recordingsPath,
                    )
                }
            }
        }
        return results
    }

    fun deleteRecording(context: Context, uri: Uri): Boolean = runCatching {
        context.contentResolver.delete(uri, null, null) > 0
    }.getOrDefault(false)

    fun storageDisplayPath(): String = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        "Recordings/Call/"
    } else {
        "Music/CallRecordings/"
    }
}
