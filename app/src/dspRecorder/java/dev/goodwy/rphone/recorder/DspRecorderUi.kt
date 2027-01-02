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

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.goodwy.rphone.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * Full settings card for the non-root `AudioRecord` + DSP call recorder.
 * Provides an On/Off switch, live permission & Accessibility status, gain slider,
 * and a shortcut to browse/play `.m4a` files saved in `Recordings/Call/`.
 */
@Composable
fun DspRecorderControlsCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember { DspRecorderPreferences(context) }

    var isEnabled by remember { mutableStateOf(prefs.isEnabled()) }
    var gain by remember { mutableFloatStateOf(prefs.getGainMultiplier()) }
    var hasMicPermission by remember { mutableStateOf(checkMicPermission(context)) }
    val isA11yConnected by CallAccessibilityService.isConnected.collectAsState()
    var showFilesDialog by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasMicPermission = granted
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasMicPermission = checkMicPermission(context)
                isEnabled = prefs.isEnabled()
                gain = prefs.getGainMultiplier()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val next = !isEnabled
                        isEnabled = next
                        prefs.setEnabled(next)
                        if (next && !hasMicPermission) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = if (isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.dsp_recorder_toggle_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(
                            if (isEnabled) R.string.dsp_recorder_toggle_on else R.string.dsp_recorder_toggle_off,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = isEnabled,
                    onCheckedChange = { next ->
                        isEnabled = next
                        prefs.setEnabled(next)
                        if (next && !hasMicPermission) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                )
            }

            AnimatedVisibility(visible = isEnabled) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(10.dp))

                    // Microphone permission status row
                    StatusActionRow(
                        leadingIcon = Icons.Rounded.Mic,
                        title = stringResource(R.string.dsp_recorder_mic_title),
                        subtitle = stringResource(
                            if (hasMicPermission) R.string.dsp_recorder_mic_granted else R.string.dsp_recorder_mic_missing,
                        ),
                        ok = hasMicPermission,
                        onClick = {
                            if (!hasMicPermission) {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Accessibility service status row
                    StatusActionRow(
                        leadingIcon = Icons.Rounded.AccessibilityNew,
                        title = stringResource(R.string.dsp_recorder_a11y_title),
                        subtitle = stringResource(
                            if (isA11yConnected) R.string.dsp_recorder_a11y_enabled else R.string.dsp_recorder_a11y_disabled,
                        ),
                        ok = isA11yConnected,
                        onClick = { openAccessibilitySettings(context) },
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Software PCM gain slider
                    Text(
                        text = stringResource(R.string.dsp_recorder_gain_label, gain),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Slider(
                        value = gain,
                        onValueChange = { value ->
                            gain = value
                            prefs.setGainMultiplier(value)
                        },
                        valueRange = DspRecorderPreferences.MIN_UI_GAIN..DspRecorderPreferences.MAX_UI_GAIN,
                        steps = 5, // 1.0, 1.5, 2.0, 2.5, 3.0, 3.5, 4.0
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showFilesDialog = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        R.string.dsp_recorder_view_files,
                        DspRecordingsRepository.storageDisplayPath(),
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }

    if (showFilesDialog) {
        DspRecordingsDialog(onDismiss = { showFilesDialog = false })
    }
}

/**
 * Compact On/Off bar for embedding above `:recorder`'s `SettingsScreen` so the toggle
 * is always reachable in both Free and Pro states on `github` and `rustore` builds.
 */
@Composable
fun DspRecorderCompactBar(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember { DspRecorderPreferences(context) }

    var isEnabled by remember { mutableStateOf(prefs.isEnabled()) }
    var showSheetDialog by remember { mutableStateOf(false) }
    val isA11yConnected by CallAccessibilityService.isConnected.collectAsState()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isEnabled = prefs.isEnabled()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = if (isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.dsp_recorder_section_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when {
                        !isEnabled -> stringResource(R.string.dsp_recorder_toggle_off)
                        !isA11yConnected -> stringResource(R.string.dsp_recorder_a11y_disabled)
                        else -> stringResource(R.string.dsp_recorder_toggle_on)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = { showSheetDialog = true }) {
                Text(stringResource(R.string.dsp_recorder_options))
            }
            Switch(
                checked = isEnabled,
                onCheckedChange = { next ->
                    isEnabled = next
                    prefs.setEnabled(next)
                    if (next && !checkMicPermission(context)) {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
            )
        }
    }

    if (showSheetDialog) {
        AlertDialog(
            onDismissRequest = { showSheetDialog = false },
            title = { Text(stringResource(R.string.dsp_recorder_section_title)) },
            text = {
                DspRecorderControlsCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                )
            },
            confirmButton = {
                TextButton(onClick = { showSheetDialog = false }) {
                    Text(stringResource(R.string.dsp_recorder_dialog_close))
                }
            },
        )
    }
}

/**
 * Dialog listing all `.m4a` call recordings stored via `MediaStore` in `Recordings/Call/`
 * (or `Music/CallRecordings/` on API 29–30), with inline playback, share, and delete actions.
 */
@Composable
fun DspRecordingsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var recordings by remember { mutableStateOf<List<DspRecordingFile>>(emptyList()) }
    var playingUri by remember { mutableStateOf<Uri?>(null) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopPlayback() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        playingUri = null
    }

    LaunchedEffect(Unit) {
        recordings = withContext(Dispatchers.IO) {
            DspRecordingsRepository.listRecordings(context)
        }
    }

    DisposableEffect(Unit) {
        onDispose { stopPlayback() }
    }

    AlertDialog(
        onDismissRequest = {
            stopPlayback()
            onDismiss()
        },
        title = { Text(stringResource(R.string.dsp_recorder_dialog_title)) },
        text = {
            if (recordings.isEmpty()) {
                Text(
                    text = stringResource(
                        R.string.dsp_recorder_dialog_empty,
                        DspRecordingsRepository.storageDisplayPath(),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(recordings, key = { it.uri.toString() }) { item ->
                        val isPlaying = playingUri == item.uri
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    if (isPlaying) {
                                        stopPlayback()
                                    } else {
                                        stopPlayback()
                                        runCatching {
                                            MediaPlayer().apply {
                                                setDataSource(context, item.uri)
                                                setOnCompletionListener {
                                                    stopPlayback()
                                                }
                                                prepare()
                                                start()
                                                mediaPlayer = this
                                                playingUri = item.uri
                                            }
                                        }
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(
                                        if (isPlaying) R.string.dsp_recorder_pause else R.string.dsp_recorder_play,
                                    ),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = formatRecordingMeta(item),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "audio/mp4"
                                        putExtra(Intent.EXTRA_STREAM, item.uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(shareIntent, item.displayName))
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = stringResource(R.string.dsp_recorder_share),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (isPlaying) stopPlayback()
                                    scope.launch {
                                        val deleted = withContext(Dispatchers.IO) {
                                            DspRecordingsRepository.deleteRecording(context, item.uri)
                                        }
                                        if (deleted) {
                                            recordings = recordings.filterNot { it.uri == item.uri }
                                        }
                                    }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = stringResource(R.string.dsp_recorder_delete),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    stopPlayback()
                    onDismiss()
                },
            ) {
                Text(stringResource(R.string.dsp_recorder_dialog_close))
            }
        },
    )
}

@Composable
private fun StatusActionRow(
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    ok: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            )
        }
        Icon(
            imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
            contentDescription = null,
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp),
        )
    }
}

private fun checkMicPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED

private fun openAccessibilitySettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            },
        )
    }
}

private fun formatRecordingMeta(item: DspRecordingFile): String {
    val dateStr = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
        .format(Date(item.dateAddedSeconds * 1000L))
    val totalSec = (item.durationMs / 1000L).coerceAtLeast(0L)
    val durStr = String.format(Locale.US, "%d:%02d", totalSec / 60L, totalSec % 60L)
    val kb = item.sizeBytes / 1024L
    return "$dateStr · $durStr · ${kb} KB"
}
