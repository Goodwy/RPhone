package dev.goodwy.callrecorder.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.goodwy.callrecorder.ui.common.DualRecordingAvatar
import dev.goodwy.callrecorder.ui.theme.MyColors.cardColor
import dev.goodwy.callrecorder.ui.theme.recorderScaledShape
import dev.goodwy.callrecorder.ui.theme.rememberRecorderAppRoundness
import dev.goodwy.callrecorder.ui.viewmodels.HomeViewModel
import dev.goodwy.callrecorder.ui.viewmodels.PlaybackViewModel
import dev.goodwy.core.modal.data.RecordingItem
import dev.goodwy.core.R
import dev.goodwy.core.controller.util.doHapticIfNeed
import dev.goodwy.core.controller.util.forceLtr
import dev.goodwy.core.controller.util.formatDate
import dev.goodwy.core.view.components.NavigationIcon
import dev.goodwy.core.view.components.RillAvatar
import dev.goodwy.core.view.components.RillIconButton
import dev.goodwy.core.view.components.Title
import dev.goodwy.core.view.components.WavySlider
import java.util.concurrent.TimeUnit

@Composable
fun PlaybackScreen(
    recording: RecordingItem,
    onBack: () -> Unit,
    highlightQuery: String = "",
    onOpenContactInfo: ((RecordingItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val vm: PlaybackViewModel = viewModel()
    val homeVm: HomeViewModel = viewModel()
    val context = LocalContext.current
    val appRoundness = rememberRecorderAppRoundness()
    val isPlaying by vm.isPlaying.collectAsState()
    val position by vm.currentPosition.collectAsState()
    val duration by vm.duration.collectAsState()
    val playbackSpeed by vm.playbackSpeed.collectAsState()
    val note by vm.note.collectAsState()

    LaunchedEffect(recording.uri) { vm.load(recording.uri) }
    DisposableEffect(Unit) { onDispose { vm.resetOnLeave() } }
    BackHandler { onBack() }

    val title = when {
        recording.isMergedCall || recording.isMultiCall -> {
            val p1 = recording.contactName?.ifBlank { null } ?: recording.phoneNumber
            val p2 = recording.secondContactName?.ifBlank { null } ?: recording.secondPhoneNumber ?: ""
            if (p2.isNotBlank()) "$p1 & $p2" else p1
        }
        else -> recording.contactName?.ifBlank { null } ?: if (recording.phoneNumber == "Unknown") stringResource(R.string.label_unknown_number) else recording.phoneNumber
    }
    val subtitle = when {
        recording.isMergedCall || recording.isMultiCall -> {
            val n1 = recording.phoneNumber
            val n2 = recording.secondPhoneNumber ?: ""
            if (n2.isNotBlank()) "$n1 • $n2" else n1
        }
        else -> recording.contactName?.let { recording.phoneNumber } ?: ""
    }
    val dateStr = recording.date?.time?.let { context.formatDate(it)} ?: ""
    val isIncoming  = recording.direction == "in"
    // accentColor is theme-driven and the same for both directions — direction is shown via badge
    val accentColor = MaterialTheme.colorScheme.primary

    // Load contact photo
    var photoBitmap by remember(recording.phoneNumber) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(recording.phoneNumber) {
        photoBitmap = homeVm.loadContactPhoto(context, recording.phoneNumber)
    }
    var secondPhotoBitmap by remember(recording.secondPhoneNumber) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(recording.secondPhoneNumber) {
        if (!recording.secondPhoneNumber.isNullOrBlank()) {
            secondPhotoBitmap = homeVm.loadContactPhoto(context, recording.secondPhoneNumber!!)
        }
    }

    var displayPosition by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, position) {
        if (!isPlaying) {
            displayPosition = position.toFloat()
        }
    }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            withFrameNanos {
                val currentMs = vm.player.currentPosition.coerceAtLeast(0L).toFloat()
                displayPosition += (currentMs - displayPosition) * 0.35f
            }
        }
    }

    var showInfoDialog  by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Title(stringResource(R.string.recording)) },
                navigationIcon = {
                    NavigationIcon(onClick = { doHapticIfNeed(context); onBack() })
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                actions = {
                    RillIconButton(
                        onClick = { doHapticIfNeed(context); showInfoDialog = true },
                        imageVector = Icons.Outlined.Info,
                        contentDescription = stringResource(R.string.details)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        val density = LocalDensity.current
        val isImeVisible = WindowInsets.ime.getBottom(density) > 0
        val scrollState = rememberScrollState()

        LaunchedEffect(isImeVisible) {
            if (isImeVisible) {
                scrollState.animateScrollTo(scrollState.maxValue)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding())
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Call info card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                onClick = { if (onOpenContactInfo != null) { doHapticIfNeed(context); onOpenContactInfo(recording) } },
                shape = recorderScaledShape(appRoundness, 28f),
                color = cardColor
            ) {
                Row(modifier = Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (recording.isMultiCall && !recording.secondPhoneNumber.isNullOrBlank()) {
                            val p1 = recording.contactName?.ifBlank { null } ?: if (recording.phoneNumber != "Unknown") recording.phoneNumber.forceLtr() else "Unknown"
                            val p2 = recording.secondContactName?.ifBlank { null } ?: recording.secondPhoneNumber!!.forceLtr()
                            DualRecordingAvatar(
                                name1 = p1,
                                number1 = recording.phoneNumber,
                                photo1 = photoBitmap,
                                name2 = p2,
                                number2 = recording.secondPhoneNumber ?: "",
                                photo2 = secondPhotoBitmap,
                                size = 56.dp
                            )
                        } else {
                            RillAvatar(
                                name = recording.contactName?.ifBlank { null } ?: if (recording.phoneNumber != "Unknown") recording.phoneNumber.forceLtr() else "Unknown",
                                photoUri = recording.photoUri,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = title, style = MaterialTheme.typography.titleMedium, lineHeight = MaterialTheme.typography.bodyMedium.fontSize, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        if (subtitle.isNotBlank() && subtitle != "Unknown") Text(text = subtitle, style = MaterialTheme.typography.bodySmall, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (dateStr.isNotBlank()) { Spacer(Modifier.height(2.dp)); Text(text = dateStr, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    Surface(shape = recorderScaledShape(appRoundness, 8f), color = accentColor.copy(alpha = 0.12f)) {
                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(imageVector = if (isIncoming) Icons.AutoMirrored.Rounded.CallReceived else Icons.AutoMirrored.Rounded.CallMade, contentDescription = null, tint = accentColor, modifier = Modifier.size(14.dp))
                            Text(text = if (isIncoming) stringResource(R.string.incoming) else stringResource(R.string.outgoing), style = MaterialTheme.typography.labelSmall, color = accentColor, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            // Player card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = recorderScaledShape(appRoundness, 28f),
                colors = CardDefaults.cardColors(containerColor = cardColor),
                elevation = CardDefaults.cardElevation(0.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                        var isSeeking by remember { mutableStateOf(false) }
                        var seekValue by remember { mutableFloatStateOf(0f) }

                        val displayMs: Float = when {
                            isSeeking -> seekValue * duration
                            else      -> displayPosition
                        }

                        val sliderPosition = if (duration > 0) (displayMs / duration).coerceIn(0f, 1f) else 0f

                        WavySlider(
                            value = sliderPosition.coerceIn(0f, 1f),
                            onValueChange = { newVal ->
                                if (!isSeeking) seekValue = sliderPosition
                                isSeeking = true
                                seekValue = newVal
                            },
                            onValueChangeFinished = {
                                if (duration > 0) {
                                    val targetMs = (seekValue * duration).toLong()
                                    vm.seekTo(targetMs)
                                    displayPosition = targetMs.toFloat()
                                }
                                isSeeking = false
                            },
                            isPlaying = isPlaying,
                            activeColor = accentColor,
                            inactiveColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            handleColor = accentColor,
                            sliderHeight = 32.dp,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = formatMs(if (isSeeking) (seekValue * duration).toLong() else displayMs.toLong()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            SpeedCycleButton(currentSpeed = playbackSpeed, onCycle = { vm.setPlaybackSpeed(nextSpeed(playbackSpeed)) })
                            Text(text = formatMs(duration), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton(onClick = { doHapticIfNeed(context); vm.seekBack() }, modifier = Modifier.size(52.dp), colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                            Icon(Icons.Rounded.Replay5, contentDescription = "Back 5s", modifier = Modifier.size(26.dp))
                        }
                        FilledIconButton(onClick = { doHapticIfNeed(context); vm.togglePlayPause() }, modifier = Modifier.size(68.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = accentColor)) {
                            Icon(imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (isPlaying) "Pause" else "Play", modifier = Modifier.size(36.dp), tint = MaterialTheme.colorScheme.onPrimary)
                        }
                        FilledTonalIconButton(onClick = { doHapticIfNeed(context); vm.seekForward() }, modifier = Modifier.size(52.dp), colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                            Icon(Icons.Rounded.Forward5, contentDescription = "Forward 5s", modifier = Modifier.size(26.dp))
                        }
                    }
                }
            }

            // Notes card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = recorderScaledShape(appRoundness, 28f),
                colors = CardDefaults.cardColors(containerColor = cardColor),
                elevation = CardDefaults.cardElevation(0.dp)
            ) {
                Column(modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
//                        Icon(imageVector = Icons.Rounded.Notes, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        Text(text = stringResource(R.string.recording_notes), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                        if (highlightQuery.isNotBlank() && note.lowercase().contains(highlightQuery.lowercase())) {
                            Spacer(Modifier.width(4.dp))
                            Surface(shape = recorderScaledShape(appRoundness, 4f), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)) {
                                Text(
                                    text = "match",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    TextField(
                        value = note,
                        onValueChange = {
                            vm.updateNote(it)
                            homeVm.updateNote(recording.uri, it)
                        },
                        placeholder = {
                            Text(stringResource(R.string.add_recording_notes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp),
                        shape = recorderScaledShape(appRoundness, 16f),
                        colors = TextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        )
                    )
                    // Highlighted note view — shown when there's a search query match
                    if (highlightQuery.isNotBlank() && note.isNotBlank()) {
                        val primary = MaterialTheme.colorScheme.primary
                        val onSurface = MaterialTheme.colorScheme.onSurface
                        val highlighted = remember(note, highlightQuery) { buildHighlightedText(note, highlightQuery, primary, onSurface) }
                        if (highlighted != null) {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                            Text(text = "Preview with highlights:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(text = highlighted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (!isImeVisible) {
                Spacer(Modifier.navigationBarsPadding())
                Spacer(Modifier.height(130.dp))
            } else {
                Spacer(Modifier.height(16.dp))
            }
        }

        if (showInfoDialog) {
            RecordingInfoDialog(item = recording, onDismiss = { showInfoDialog = false })
        }
    }
}

private fun buildHighlightedText(
    text: String,
    query: String,
    highlightColor: Color,
    textColor: Color
): androidx.compose.ui.text.AnnotatedString? {
    if (query.isBlank()) return null
    val lowerText = text.lowercase()
    val lowerQuery = query.lowercase()
    if (!lowerText.contains(lowerQuery)) return null
    return buildAnnotatedString {
        var start = 0
        while (true) {
            val idx = lowerText.indexOf(lowerQuery, start)
            if (idx == -1) {
                withStyle(SpanStyle(color = textColor)) { append(text.substring(start)) }
                break
            }
            withStyle(SpanStyle(color = textColor)) { append(text.substring(start, idx)) }
            withStyle(SpanStyle(color = highlightColor, fontWeight = FontWeight.Bold, background = highlightColor.copy(alpha = 0.18f))) {
                append(text.substring(idx, idx + query.length))
            }
            start = idx + query.length
        }
    }
}

fun formatMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val mins = TimeUnit.MILLISECONDS.toMinutes(ms)
    val secs = TimeUnit.MILLISECONDS.toSeconds(ms) % 60
    return "%d:%02d".format(mins, secs)
}

internal val SPEED_PRESETS = listOf(0.75f, 1f, 1.5f, 2f)

internal fun nextSpeed(current: Float): Float {
    val idx = SPEED_PRESETS.indexOfFirst { kotlin.math.abs(it - current) < 0.001f }
    return if (idx == -1) 1f else SPEED_PRESETS[(idx + 1) % SPEED_PRESETS.size]
}

internal fun formatSpeed(speed: Float): String {
    // 0.75 → "0.75×", 1.0 → "1×", 1.5 → "1.5×"
    val s = if (speed == speed.toInt().toFloat()) {
        speed.toInt().toString()
    } else {
        speed.toString().removeSuffix("0")   // "1.50" → "1.5"
    }
    return "$s×"
}

@Composable
internal fun SpeedCycleButton(
    currentSpeed: Float,
    onCycle: () -> Unit,
) {
    val context = LocalContext.current
    val isDefault = kotlin.math.abs(currentSpeed - 1f) < 0.001f
    val bgColor = if (isDefault) MaterialTheme.colorScheme.surfaceContainerHigh
    else MaterialTheme.colorScheme.primaryContainer
    val contentColor = if (isDefault) MaterialTheme.colorScheme.onSurfaceVariant
    else MaterialTheme.colorScheme.onPrimaryContainer
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bgColor)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = contentColor)
            ) {
                doHapticIfNeed(context)
                onCycle()
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = formatSpeed(currentSpeed),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
}
