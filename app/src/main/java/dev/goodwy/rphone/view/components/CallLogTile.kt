package dev.goodwy.rphone.view.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.CallLog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.minus
import androidx.compose.foundation.layout.plus
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Report
import androidx.compose.material.icons.rounded.ReportOff
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import dev.goodwy.core.R
import dev.goodwy.core.controller.util.formatDate
import dev.goodwy.core.controller.util.formatSecondsToShortTimeString
import dev.goodwy.core.modal.data.RecordingItem
import dev.goodwy.core.view.components.RillIconButton
import dev.goodwy.core.view.components.RillTextButton
import dev.goodwy.core.view.theme.customColors
import dev.goodwy.rphone.controller.util.forceLtr
import dev.goodwy.rphone.controller.util.getPhoneTypeText
import dev.goodwy.rphone.controller.util.launchInternetSearch
import dev.goodwy.rphone.modal.data.CallLogEntry
import dev.goodwy.rphone.modal.data.SpamCategory
import dev.goodwy.rphone.modal.db.SpamNumberEntity
import dev.goodwy.rphone.controller.util.numbersLikelyMatch

@Composable
fun CallLogTileSimple(
    log: CallLogEntry,
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onCallClick: () -> Unit = {},
    selected: Boolean = false,
    showNumber: Boolean,
    showSimLabel: Boolean,
    matchingRecording: RecordingItem? = null,
    onRecordingClick: ((RecordingItem) -> Unit)? = null,
) {
    val context   = LocalContext.current
    val icon = when (log.type) {
        CallLog.Calls.INCOMING_TYPE -> Icons.AutoMirrored.Filled.CallReceived
        CallLog.Calls.OUTGOING_TYPE -> Icons.AutoMirrored.Filled.CallMade
        CallLog.Calls.MISSED_TYPE   -> Icons.AutoMirrored.Filled.CallMissed
        CallLog.Calls.REJECTED_TYPE   -> Icons.AutoMirrored.Filled.CallMissed
        CallLog.Calls.BLOCKED_TYPE   -> Icons.Filled.Block
        else                        -> Icons.Default.Call
    }
    val typeText = when (log.type) {
        CallLog.Calls.INCOMING_TYPE -> stringResource(R.string.incoming)
        CallLog.Calls.OUTGOING_TYPE -> stringResource(R.string.outgoing)
        CallLog.Calls.MISSED_TYPE   -> stringResource(R.string.missed)
        CallLog.Calls.REJECTED_TYPE -> stringResource(R.string.rejected)
        CallLog.Calls.BLOCKED_TYPE  -> stringResource(R.string.blocked)
        else                        -> stringResource(R.string.call)
    }
    val headlineText = if (showNumber) log.number.forceLtr() + "  •  " + typeText else typeText
    val simLabel = if (showSimLabel && log.simLabel != null) log.simLabel + " • " else ""
    val duration = if (log.duration > 0) " • " + context.formatSecondsToShortTimeString(log.duration.toInt()) else ""
    CallLogListItemSimple(
        headline = headlineText,
        supporting = simLabel + context.formatDate(log.date) + duration,
        leadingIcon = icon,
        iconContainerColor = if (log.type == CallLog.Calls.MISSED_TYPE || log.type == CallLog.Calls.REJECTED_TYPE) MaterialTheme.colorScheme.error else null,
        onClick = onClick,
        onLongClick = onLongClick,
        selected = selected,
        matchingRecording = matchingRecording,
        onRecordingClick = onRecordingClick,
    )
}

@Composable
fun CallLogTile(
    log: CallLogEntry,
    directCall: Boolean,
    onTileClick: (CallLogEntry) -> Unit,
    onLongClick: (CallLogEntry) -> Unit,
    onCallClick: (CallLogEntry) -> Unit,
    onAvatarClick: ((CallLogEntry) -> Unit)? = null,
    onAddClick: ((CallLogEntry) -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onEdit: () -> Unit,
    onShowHistory: () -> Unit,
    onSpam: () -> Unit,
    spamEntry: SpamNumberEntity? = null,
    protectionEnabled: Boolean,
    doHaptic: () -> Unit,
    isSelected: Boolean = false,
    selectionMode: Boolean = false,
    showSimLabel: Boolean
) {
    val context   = LocalContext.current
    var showMenu  by remember { mutableStateOf(false) }

    // Resolve the spam category once for both the badge and the menu item state.
    val spamCategory = remember(spamEntry) {
        spamEntry?.let { SpamCategory.fromStorageKey(it.category) }
    }
    val isReportedAsSpam = spamEntry != null
    val isMissed = when (log.type) {
        CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE -> true
        else -> false
    }
    val spamLabelRes = if (isReportedAsSpam && log.type != CallLog.Calls.OUTGOING_TYPE) spamCategoryLabelRes(spamCategory) else null

    Box(modifier = Modifier.fillMaxWidth()) {
        val simLabel = if (showSimLabel && log.simLabel != null) " • " + log.simLabel else ""
        val spamLabel = if (spamLabelRes != null) stringResource(spamLabelRes) + " • " else ""
        val displayNumber = if (log.formattedNumber.isBlank()) stringResource(R.string.label_unknown_number) else log.formattedNumber.forceLtr()
        val displayName =
            if (log.name == log.number) displayNumber
            else log.name?.ifBlank { displayNumber } ?: displayNumber.ifBlank { stringResource(R.string.label_unknown_number) }
        val avatarName =
            if (log.name == log.number) log.number.forceLtr() else log.name?.ifBlank { log.number } ?: log.number.ifBlank { "Unknown" }
        CallLogListItem(
            log = log,
            headline = buildString {
                append(displayName)
                if (log.count > 1) append(" (${log.count})")
            },
            supporting = buildString {
                if (log.name != null && log.name != log.number) {
                    val typeLabel = getPhoneTypeText(context, log.phoneType, log.phoneLabel)
                    append(spamLabel + typeLabel + " • " + context.formatDate(log.date, true) + simLabel)
                } else {
                    append(spamLabel + context.formatDate(log.date, true) + simLabel)
                }
            },
            supportingTextColor = if (isMissed || spamLabelRes != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f),
            avatarName  = avatarName,
            photoUri    = log.photoUri,
            supportingIcon = when (log.type) {
                CallLog.Calls.MISSED_TYPE   -> Icons.AutoMirrored.Filled.CallMissed
                CallLog.Calls.INCOMING_TYPE -> Icons.AutoMirrored.Filled.CallReceived
                CallLog.Calls.OUTGOING_TYPE -> Icons.AutoMirrored.Filled.CallMade
                CallLog.Calls.REJECTED_TYPE -> Icons.AutoMirrored.Filled.CallMissed
                CallLog.Calls.BLOCKED_TYPE  -> Icons.Filled.Block
                else                        -> Icons.Rounded.Call
            },
            supportingIconColor = if (isMissed) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.9f),
            onCallClick = { onCallClick(log) },
            onAvatarClick = { if (onAvatarClick != null) onAvatarClick(log) },
            onAvatarLongClick = { showMenu = true },
            onAddClick = { if (onAddClick != null) onAddClick(log) },
            onShowHistory = onShowHistory,
            directCall = directCall,
            onLongClick = { onLongClick(log) },
            isMenuOpen  = showMenu && !selectionMode,
            onClick     = { onTileClick(log) },
            doHaptic = doHaptic,
            isSelected = isSelected,
            selectionMode = selectionMode,
            showSimLabel = showSimLabel,
        )

        AnimatedVisibility(
            visible = showMenu,
            enter = slideInVertically(initialOffsetY = { -it }, animationSpec = tween(320, easing = FastOutSlowInEasing)) + fadeIn(tween(280)),
            exit  = slideOutVertically(targetOffsetY = { -it }, animationSpec = tween(420, easing = FastOutLinearInEasing)) + fadeOut(tween(380))
        ) {
            DropdownMenu(
                shape = MaterialTheme.shapes.large,
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                offset = DpOffset(72.dp, 72.dp),
            ) {
                DropdownMenuItem(
                    contentPadding = PaddingValues(start = 20.dp, end = 26.dp),
                    text = { Text(stringResource(R.string.select)) },
                    leadingIcon = { Icon(Icons.Outlined.CheckCircle, null) },
                    onClick = {
                        showMenu = false
                        onLongClick(log)
                    }
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
                DropdownMenuItem(
                    contentPadding = PaddingValues(start = 20.dp, end = 26.dp),
                    text = { Text(stringResource(R.string.call)) },
                    leadingIcon = { Icon(Icons.Rounded.Call, null) },
                    onClick = {
                        showMenu = false
                        doHaptic()
                        onCallClick(log)
                    }
                )
                if (log.number.isNotBlank()) {
                    val phoneNumber = log.number.forceLtr()
                    DropdownMenuItem(
                        contentPadding = PaddingValues(start = 20.dp, end = 26.dp),
                        text = { Text(stringResource(R.string.message)) },
                        leadingIcon = { Icon(ImageVector.vectorResource(id = R.drawable.ic_message_filled), null) },
                        onClick = {
                            showMenu = false
                            doHaptic()
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                data = "sms:$phoneNumber".toUri()
                            }
                            context.startActivity(intent)
                        }
                    )
                }
                DropdownMenuItem(
                    contentPadding = PaddingValues(start = 20.dp, end = 26.dp),
                    text = { Text(stringResource(R.string.edit_number_before_call)) },
                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                    onClick = {
                        showMenu = false
                        onEdit()
                    }
                )
                DropdownMenuItem(
                    contentPadding = PaddingValues(start = 20.dp, end = 26.dp),
                    text = { Text(stringResource(R.string.copy)) },
                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                    onClick = {
                        showMenu = false
                        doHaptic()
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Phone number", log.number))
                    }
                )
                DropdownMenuItem(
                    contentPadding = PaddingValues(start = 20.dp, end = 26.dp),
                    text = { Text(stringResource(R.string.show_full_history)) },
                    leadingIcon = { Icon(Icons.Rounded.History, null) },
                    onClick = {
                        showMenu = false
                        onShowHistory()
                    }
                )
                if (log.number.isNotBlank()) {
                    DropdownMenuItem(
                        contentPadding = PaddingValues(start = 20.dp, end = 26.dp),
                        text = { Text(stringResource(R.string.lookup)) },
                        leadingIcon = { Icon(Icons.Rounded.TravelExplore, null) },
                        onClick = {
                            showMenu = false
                            doHaptic()
                            context.launchInternetSearch(log.number)
                        }
                    )
                    if (protectionEnabled) {
                        DropdownMenuItem(
                            contentPadding = PaddingValues(start = 20.dp, end = 26.dp),
                            text = { Text(stringResource(if (isReportedAsSpam) R.string.spam_category_not_spam else R.string.spam_report_action)) },
                            leadingIcon = {
                                Icon(
                                    if (isReportedAsSpam) Icons.Rounded.ReportOff else Icons.Rounded.Report, null,
                                    tint = if (isReportedAsSpam) LocalContentColor.current else MaterialTheme.colorScheme.error) },
                            onClick = {
                                showMenu = false
                                onSpam()
                            }
                        )
                    }
                }
                if (onDelete != null) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                    DropdownMenuItem(
                        contentPadding = PaddingValues(start = 20.dp, end = 24.dp),
                        text = { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(ImageVector.vectorResource(id = R.drawable.ic_delete), null, tint = MaterialTheme.colorScheme.error) },
                        onClick = {
                            showMenu = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

fun findMatchingRecording(
    log: CallLogEntry,
    recordings: List<RecordingItem>,
//    contactPhoneNumbers: List<String> = emptyList()
): RecordingItem? {
    if (recordings.isEmpty()) return null

    // Call timestamps to match against (single or grouped dates)
    val callTimestamps = listOf(log.date) //if (log.date.isNotEmpty()) log.dates else listOf(log.date)

    // Filter recordings that belong to this phone number / contact
    val candidateRecordings = recordings.filter { rec ->
        val recDate = rec.date?.time ?: return@filter false
        val numberMatches = numbersLikelyMatch(rec.phoneNumber, log.number) ||
//                contactPhoneNumbers.any { numbersLikelyMatch(rec.phoneNumber, it) } ||
                ((rec.phoneNumber.isBlank() || rec.phoneNumber == "Unknown") &&
                        !rec.contactName.isNullOrBlank() && !log.name.isNullOrBlank() &&
                        rec.contactName.equals(log.name, ignoreCase = true))

        if (!numberMatches) return@filter false

        // Timing match: check if recDate is close to any of the call's timestamps
        // Allow up to 120s (2 mins) window before/after call start, or within call duration interval
        callTimestamps.any { callStart ->
            val diff = kotlin.math.abs(recDate - callStart)
            val callDurationMs = log.duration * 1000L
            diff <= 120_000L || (recDate in (callStart - 30_000L)..(callStart + callDurationMs + 30_000L))
        }
    }

    if (candidateRecordings.isEmpty()) return null

    // Pick the best match with the smallest timing difference to the closest call timestamp
    return candidateRecordings.minByOrNull { rec ->
        val recDate = rec.date!!.time
        callTimestamps.minOf { callStart -> kotlin.math.abs(recDate - callStart) }
    }
}

private fun spamCategoryLabelRes(category: SpamCategory?): Int = when (category) {
    SpamCategory.TELEMARKETER -> R.string.spam_category_telemarketer
    SpamCategory.SCAM -> R.string.spam_category_scam
    SpamCategory.ROBOCALL -> R.string.spam_category_robocall
    SpamCategory.SPOOFED -> R.string.spam_category_spoofed
    SpamCategory.PRIVATE_NUMBER -> R.string.spam_category_private
    SpamCategory.UNKNOWN_CALLER -> R.string.spam_category_unknown
    SpamCategory.USER_REPORTED -> R.string.spam_category_reported
    SpamCategory.SPAM, SpamCategory.NONE -> R.string.spam_category_spam
    else -> R.string.spam_category_spam
}

@Composable
fun BatchCallLogActionBar(
    selectedCount: Int,
    onClearSelection: () -> Unit,
    onDelete: () -> Unit,
    onClearAll: (() -> Unit)? = null,
    onBlock: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    onCallLogs: (() -> Unit)? = null,
    onDeselect: () -> Unit,
    onSelectAll: () -> Unit,
    doHaptic: () -> Unit,
    isAllSelected: Boolean
) {
    var showSelectionMenuOuter by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showClearAllConfirm by remember { mutableStateOf(false) }
    var showBlockConfirm by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth(),
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RillIconButton(
                onClick = {
                    doHaptic()
                    onClearSelection()
                },
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.cancel)
            )
            RillTextButton(
                onClick = {
                    doHaptic()
                    if (isAllSelected) onDeselect() else onSelectAll()
                },
                text = stringResource(R.string.selected_items, selectedCount),
                toast = if (isAllSelected) stringResource(R.string.deselect_all) else stringResource(R.string.select_all)
            )
            Spacer(modifier = Modifier.weight(1f))
            if (onBlock != null) {
                RillIconButton(
                    onClick = {
                        doHaptic()
                        showBlockConfirm = true
                    },
                    imageVector = Icons.Rounded.Block,
                    contentDescription = stringResource(R.string.action_block_number)
                )
            }
            RillIconButton(
                onClick = {
                    doHaptic()
                    showDeleteConfirm = true
                },
                imageVector = ImageVector.vectorResource(id = R.drawable.ic_delete),
                contentDescription = stringResource(R.string.delete_call_logs)
            )

            Box {
                RillIconButton(
                    onClick = {
                        doHaptic()
                        showSelectionMenuOuter = true
                    },
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.more)
                )
                DropdownMenu(shape = MaterialTheme.shapes.large, expanded = showSelectionMenuOuter, onDismissRequest = { showSelectionMenuOuter = false }) {
                    if (onClearAll != null) {
                        DropdownMenuItem(
                            contentPadding = PaddingValues(start = 16.dp, end = 20.dp),
                            text = { Text(stringResource(R.string.clear_all_filtered_logs), color = MaterialTheme.colorScheme.error, lineHeight = MaterialTheme.typography.bodyMedium.fontSize) },
                            leadingIcon = { Icon(ImageVector.vectorResource(id = R.drawable.ic_delete_sweep), stringResource(R.string.clear_all_filtered_logs), tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                doHaptic()
                                showSelectionMenuOuter = false
                                showClearAllConfirm = true
                            }
                        )
                    }
                    if (onShare != null) {
                        DropdownMenuItem(
                            contentPadding = PaddingValues(start = 16.dp, end = 20.dp),
                            text = { Text(stringResource(R.string.share), lineHeight = MaterialTheme.typography.bodyMedium.fontSize) },
                            leadingIcon = { Icon(Icons.Default.Share, stringResource(R.string.share)) },
                            onClick = {
                                doHaptic()
                                showSelectionMenuOuter = false
                                onShare()
                            }
                        )
                    }
                    if (onCallLogs != null) {
                        DropdownMenuItem(
                            contentPadding = PaddingValues(start = 16.dp, end = 20.dp),
                            text = { Text(stringResource(R.string.show_full_history), lineHeight = MaterialTheme.typography.bodyMedium.fontSize) },
                            leadingIcon = { Icon(Icons.Rounded.History, stringResource(R.string.show_full_history)) },
                            onClick = {
                                doHaptic()
                                showSelectionMenuOuter = false
                                onCallLogs()
                            }
                        )
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        RillDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = stringResource(R.string.delete_call_logs),
            icon = ImageVector.vectorResource(id = R.drawable.ic_delete),
            iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
            iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorRed,
            confirmButton = {
                TextButton(onClick = {
                    doHaptic()
                    onDelete()
                    showDeleteConfirm = false
                }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    doHaptic()
                    showDeleteConfirm = false }
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        ) {
            Text(
                stringResource(R.string.delete_call_logs_selected, selectedCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showBlockConfirm) {
        RillDialog(
            onDismissRequest = { showBlockConfirm = false },
            title = stringResource(R.string.call_log_block_title),
            icon = Icons.Rounded.Block,
            iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
            iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorRed,
            confirmButton = {
                TextButton(onClick = {
                    doHaptic()
                    onBlock?.invoke()
                    showBlockConfirm = false
                }) {
                    Text(stringResource(R.string.action_block), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    doHaptic()
                    showBlockConfirm = false }
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        ) {
            Text(
                stringResource(R.string.call_log_block_message, selectedCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showClearAllConfirm) {
        RillDialog(
            onDismissRequest = { showClearAllConfirm = false },
            title = stringResource(R.string.clear_all_filtered_logs),
            icon = ImageVector.vectorResource(id = R.drawable.ic_delete_sweep),
            iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
            iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorRed,
            confirmButton = {
                TextButton(onClick = {
                    doHaptic()
                    onClearAll?.invoke()
                    showClearAllConfirm = false
                }) {
                    Text(stringResource(R.string.clear), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    doHaptic()
                    showClearAllConfirm = false }
                ) {
                    Text(stringResource(R.string.cancel))
                }
            }
        ) {
            Text(
                stringResource(R.string.clear_all_filtered_logs_selected),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
