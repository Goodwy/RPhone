package dev.goodwy.rphone.view.screen

import android.annotation.SuppressLint
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.text.format.DateFormat
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PhoneDisabled
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.goodwy.rphone.MainActivity
import dev.goodwy.rphone.R
import dev.goodwy.rphone.controller.CallViewModel
import dev.goodwy.rphone.controller.util.AfterCallDirection
import dev.goodwy.rphone.controller.util.AfterCallOutcome
import dev.goodwy.rphone.controller.util.AfterCallTimerPolicy
import dev.goodwy.rphone.controller.util.AutoRedialPhase
import dev.goodwy.rphone.controller.util.AutoRedialStateMachine
import dev.goodwy.rphone.controller.util.BlockedNumbersManager
import dev.goodwy.rphone.controller.util.CallBackgroundStore
import dev.goodwy.rphone.controller.util.NoteManager
import dev.goodwy.rphone.controller.util.PreferenceManager
import dev.goodwy.rphone.controller.util.SocialUtils
import dev.goodwy.rphone.controller.util.forceLtr
import dev.goodwy.rphone.controller.util.formatDuration
import dev.goodwy.rphone.controller.util.makeCall
import dev.goodwy.rphone.controller.util.shouldShowCallPhoneNumber
import dev.goodwy.rphone.controller.util.toast
import dev.goodwy.rphone.modal.data.AfterCallSession
import dev.goodwy.rphone.modal.data.getDisplayName
import dev.goodwy.rphone.modal.`interface`.IContactsRepository
import dev.goodwy.rphone.view.components.RillAvatar
import dev.goodwy.rphone.view.components.RillDialog
import dev.goodwy.rphone.view.components.rememberMessageLauncher
import dev.goodwy.rphone.view.components.rememberVideoLauncher
import dev.goodwy.rphone.view.theme.color_call_button
import dev.goodwy.rphone.view.theme.color_call_end
import dev.goodwy.rphone.view.theme.customColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.util.Date
import kotlin.math.ceil

@SuppressLint("LocalContextGetResourceValueCall")
@Composable
fun AfterCallScreen(
    session: AfterCallSession,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val preferenceManager = koinInject<PreferenceManager>()
    val contactsRepo = koinInject<IContactsRepository>()
    val callViewModel = koinInject<CallViewModel>()

    val redialPhase by callViewModel.autoRedialPhase.collectAsStateWithLifecycle()
    val settingsState by preferenceManager.settingsChanged.collectAsStateWithLifecycle()

    val autoCloseSeconds = remember(settingsState) {
        preferenceManager.getAfterCallAutoCloseSeconds()
    }
    val maxRedialAttempts = remember(settingsState) {
        preferenceManager.getRedialAttempts()
    }
    val redialDelaySeconds = remember(settingsState) {
        preferenceManager.getRedialDelaySeconds()
    }
    val showAvatarPref = remember(settingsState) {
        preferenceManager.getBoolean(PreferenceManager.KEY_SHOW_CALL_SCREEN_AVATAR, true)
    }
    val hideSavedContactNumber = remember(settingsState) {
        preferenceManager.isHideSavedContactNumberEnabled()
    }
    val displayOrder = remember(settingsState) {
        preferenceManager.getInt(PreferenceManager.KEY_CONTACT_DISPLAY_ORDER, 0)
    }

    val messageLauncher = rememberMessageLauncher()
    val videoLauncher = rememberVideoLauncher()

    // Enriched contact / note / block state loaded asynchronously on Dispatchers.IO
    var resolvedName by remember(session.sessionId) { mutableStateOf(session.contactName) }
    var resolvedPhotoUri by remember(session.sessionId) { mutableStateOf(session.photoUri) }
    var resolvedBackgroundUri by remember(session.sessionId) { mutableStateOf(session.backgroundUri) }
    var resolvedContactId by remember(session.sessionId) { mutableStateOf(session.contactId) }
    var isSavedContact by remember(session.sessionId) { mutableStateOf(session.isSavedContact) }
    var hasUsableContactName by remember(session.sessionId) { mutableStateOf(session.hasUsableContactName) }
    var isNumberBlocked by remember(session.sessionId) { mutableStateOf(false) }
    var canBlockNumbers by remember(session.sessionId) { mutableStateOf(false) }
    var hasVideoApps by remember(session.sessionId) { mutableStateOf(false) }

    var noteText by remember(session.sessionId) { mutableStateOf("") }
    var editingNoteText by remember(session.sessionId) { mutableStateOf("") }
    var isEditingNote by remember(session.sessionId) { mutableStateOf(false) }
    var showBlockDialog by remember(session.sessionId) { mutableStateOf(false) }

    // Interaction-aware auto-close state
    var userInteracted by remember(session.sessionId) { mutableStateOf(false) }
    val totalAutoCloseMs = remember(autoCloseSeconds) { autoCloseSeconds.toLong() * 1000L }
    var remainingAutoCloseMs by remember(session.sessionId, autoCloseSeconds) {
        mutableLongStateOf(totalAutoCloseMs)
    }
    var redialTickSeed by remember(session.sessionId) { mutableIntStateOf(0) }

    val markUserInteracted: () -> Unit = {
        if (!userInteracted) {
            userInteracted = true
        }
    }

    val performHaptic: (Int) -> Unit = { constant ->
        runCatching { view.performHapticFeedback(constant) }
    }

    val cancelAndDismiss: () -> Unit = {
        callViewModel.updateAutoRedialPhase(AutoRedialPhase.Idle)
        onDismiss()
    }

    BackHandler {
        cancelAndDismiss()
    }

    // Async enrichment for contact details, calling-card backdrop, notes, video apps, and block state
    LaunchedEffect(session.sessionId, session.phoneNumber, displayOrder) {
        val number = session.phoneNumber
        if (session.isConference || number.isBlank()) return@LaunchedEffect

        withContext(Dispatchers.IO) {
            val contact = runCatching { contactsRepo.getContactByNumber(number) }.getOrNull()
            val bgResult = runCatching {
                CallBackgroundStore.resolveResult(context, number, contact?.id)
            }.getOrNull()
            val blocked = runCatching { BlockedNumbersManager.isBlocked(context, number) }.getOrDefault(false)
            val blockCapable = runCatching { BlockedNumbersManager.canBlockNumbers(context) }.getOrDefault(false)
            val existingNote = runCatching { NoteManager.readNoteByPhone(context, number) }.getOrDefault("")
            val videoAvailable = runCatching {
                SocialUtils.getInstalledSocialApps(context).any { it.videoCallAction != null }
            }.getOrDefault(false)

            withContext(Dispatchers.Main) {
                if (contact != null) {
                    resolvedContactId = contact.id.takeIf { it.isNotBlank() }
                    isSavedContact = true
                    if (contact.hasLocalName()) {
                        val localName = getDisplayName(contact, displayOrder).takeIf { it.isNotBlank() }
                        if (localName != null) {
                            resolvedName = localName
                            hasUsableContactName = true
                        }
                    }
                    if (!contact.photoUri.isNullOrBlank()) {
                        resolvedPhotoUri = contact.photoUri
                    }
                }
                if (bgResult?.uri != null) {
                    resolvedBackgroundUri = bgResult.uri
                }
                isNumberBlocked = blocked
                canBlockNumbers = blockCapable
                if (noteText.isEmpty() && existingNote.isNotEmpty()) {
                    noteText = existingNote
                }
                hasVideoApps = videoAvailable
            }
        }
    }

    // Auto-close countdown (pauses permanently on first user touch or while Auto-Redial is active)
    val shouldRunAutoClose = AfterCallTimerPolicy.shouldRunAutoClose(
        autoCloseSeconds = autoCloseSeconds,
        userInteracted = userInteracted,
        redialPhase = redialPhase
    )

    LaunchedEffect(session.sessionId, shouldRunAutoClose, autoCloseSeconds) {
        if (!shouldRunAutoClose) return@LaunchedEffect
        val tickMs = 100L
        while (remainingAutoCloseMs > 0L) {
            delay(tickMs)
            remainingAutoCloseMs = (remainingAutoCloseMs - tickMs).coerceAtLeast(0L)
        }
        cancelAndDismiss()
    }

    // Auto-Redial countdown & execution driver
    LaunchedEffect(redialPhase, redialTickSeed) {
        when (val phase = redialPhase) {
            is AutoRedialPhase.CountingDown -> {
                delay(1000L)
                val next = AutoRedialStateMachine.tickCountdown(phase)
                callViewModel.updateAutoRedialPhase(next)
                if (next is AutoRedialPhase.DialingAttempt) {
                    val accountHandle = callViewModel.getAutoRedialAccountHandle() ?: session.accountHandle
                    makeCall(context, next.targetNumber, accountHandle, resolvedContactId)
                }
            }
            is AutoRedialPhase.DialingAttempt -> {
                // Safety fallback: if Telecom never adds the call (e.g., Airplane mode / permission denied),
                // avoid getting stuck on the dialing indicator.
                delay(6000L)
                if (callViewModel.autoRedialPhase.value == phase) {
                    callViewModel.updateAutoRedialPhase(AutoRedialPhase.Idle)
                }
            }
            else -> Unit
        }
    }

    val hasBackdrop = resolvedBackgroundUri != null
    val primaryTextColor = if (hasBackdrop) Color.White else MaterialTheme.colorScheme.onSurface
    val secondaryTextColor = if (hasBackdrop) {
        Color.White.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val outcomeAccent = when (session.outcome) {
        AfterCallOutcome.COMPLETED -> color_call_button
        AfterCallOutcome.NO_ANSWER,
        AfterCallOutcome.BUSY -> MaterialTheme.colorScheme.primary
        AfterCallOutcome.DECLINED,
        AfterCallOutcome.MISSED,
        AfterCallOutcome.FAILED -> color_call_end
        AfterCallOutcome.CANCELED -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val outcomeLabel = when (session.outcome) {
        AfterCallOutcome.COMPLETED -> stringResource(R.string.call_status_ended)
        AfterCallOutcome.NO_ANSWER -> stringResource(R.string.after_call_outcome_no_answer)
        AfterCallOutcome.BUSY -> stringResource(R.string.after_call_outcome_busy)
        AfterCallOutcome.DECLINED -> stringResource(R.string.after_call_outcome_declined)
        AfterCallOutcome.MISSED -> stringResource(R.string.notif_missed_call_title)
        AfterCallOutcome.FAILED -> stringResource(R.string.after_call_outcome_failed)
        AfterCallOutcome.CANCELED -> stringResource(R.string.after_call_outcome_canceled)
    }

    val outcomeIcon: ImageVector = when (session.outcome) {
        AfterCallOutcome.MISSED -> Icons.AutoMirrored.Rounded.CallMissed
        AfterCallOutcome.FAILED,
        AfterCallOutcome.DECLINED,
        AfterCallOutcome.BUSY -> Icons.Rounded.PhoneDisabled
        else -> when (session.direction) {
            AfterCallDirection.INCOMING -> Icons.AutoMirrored.Rounded.CallReceived
            AfterCallDirection.OUTGOING -> Icons.AutoMirrored.Rounded.CallMade
        }
    }

    val showPhoneNumber = shouldShowCallPhoneNumber(
        contactName = resolvedName,
        phoneNumber = session.phoneNumber,
        isSavedContact = isSavedContact,
        hasUsableContactName = hasUsableContactName,
        hideSavedContactNumber = hideSavedContactNumber
    )

    val formattedTime = remember(session.endedAtMillis) {
        DateFormat.getTimeFormat(context).format(Date(session.endedAtMillis))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .pointerInput(session.sessionId) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    markUserInteracted()
                }
            }
    ) {
        // Optional blurred calling-card wallpaper or subtle outcome-tinted surface wash
        if (resolvedBackgroundUri != null) {
            CallingCardWallpaperImage(
                model = resolvedBackgroundUri,
                blurDp = 24,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.56f),
                                Color.Black.copy(alpha = 0.72f),
                                Color.Black.copy(alpha = 0.86f)
                            )
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                outcomeAccent.copy(alpha = 0.14f),
                                MaterialTheme.colorScheme.surface,
                                MaterialTheme.colorScheme.surface
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Top Bar: Outcome status + Close button with Auto-Close ring
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (hasBackdrop) {
                        Color.White.copy(alpha = 0.14f)
                    } else {
                        outcomeAccent.copy(alpha = 0.14f)
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = outcomeIcon,
                            contentDescription = null,
                            tint = if (hasBackdrop) Color.White else outcomeAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = outcomeLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (hasBackdrop) Color.White else outcomeAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AnimatedVisibility(
                        visible = shouldRunAutoClose && remainingAutoCloseMs > 0L,
                        enter = fadeIn(tween(200)),
                        exit = fadeOut(tween(200))
                    ) {
                        val secondsLeft = ceil(remainingAutoCloseMs / 1000.0).toInt().coerceAtLeast(1)
                        Text(
                            text = stringResource(R.string.after_call_closing_in, secondsLeft),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = secondaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End,
                        )
                    }

                    val progress = if (shouldRunAutoClose && totalAutoCloseMs > 0L) {
                        (remainingAutoCloseMs.toFloat() / totalAutoCloseMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val animatedProgress by animateFloatAsState(
                        targetValue = progress,
                        animationSpec = tween(120),
                        label = "afterCallCloseRing"
                    )

                    Box(
                        modifier = Modifier
                            .requiredSize(44.dp)
                            .clip(CircleShape)
                            .background(
                                if (hasBackdrop) Color.White.copy(alpha = 0.14f)
                                else MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                            .clickable(onClick = cancelAndDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        if (shouldRunAutoClose && totalAutoCloseMs > 0L) {
                            CircularProgressIndicator(
                                progress = { animatedProgress },
                                modifier = Modifier.fillMaxSize(),
                                strokeWidth = 2.5.dp,
                                color = if (hasBackdrop) Color.White else MaterialTheme.colorScheme.primary,
                                trackColor = Color.Transparent,
                                strokeCap = StrokeCap.Round
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = primaryTextColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Scrollable Middle Section: Identity + Auto-Redial + Quick Note
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Spacer(modifier = Modifier.height(16.dp))

                // Samsung One UI–style centered Caller Identity Header
                if (showAvatarPref) {
                    RillAvatar(
                        name = resolvedName,
                        photoUri = resolvedPhotoUri,
                        modifier = Modifier.size(96.dp),
                        shape = CircleShape
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                }

                Text(
                    text = resolvedName.forceLtr(),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = primaryTextColor,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                if (showPhoneNumber) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = session.phoneNumber.forceLtr(),
                        style = MaterialTheme.typography.titleMedium,
                        color = secondaryTextColor,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Call summary metadata line (Direction · Duration · Time · SIM)
                val directionLabel = when (session.direction) {
                    AfterCallDirection.INCOMING -> stringResource(R.string.incoming)
                    AfterCallDirection.OUTGOING -> stringResource(R.string.outgoing)
                }
                val durationPart = if (session.durationSeconds > 0L) {
                    formatDuration(session.durationSeconds)
                } else {
                    null
                }
                val summaryLine = listOfNotNull(
                    directionLabel,
                    durationPart,
                    formattedTime
                ).joinToString(" · ")

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = summaryLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = secondaryTextColor,
                        textAlign = TextAlign.Center
                    )
                }

                if (!session.simLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (hasBackdrop) {
                            Color.White.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SimCard,
                                contentDescription = null,
                                tint = secondaryTextColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = session.simLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = secondaryTextColor
                            )
                        }
                    }
                }

                // Contextual Auto-Redial Card (unanswered outgoing calls)
                val showAutoRedialCard = session.canManualAutoRedial || redialPhase !is AutoRedialPhase.Idle
                if (showAutoRedialCard) {
                    Spacer(modifier = Modifier.height(24.dp))
                    AutoRedialCard(
                        phase = redialPhase,
                        maxAttempts = maxRedialAttempts,
                        delaySeconds = redialDelaySeconds,
                        hasBackdrop = hasBackdrop,
                        onStartAutoRedial = {
                            markUserInteracted()
                            performHaptic(
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
                                else HapticFeedbackConstants.VIRTUAL_KEY
                            )
                            callViewModel.setAutoRedialAccountHandle(session.accountHandle)
                            callViewModel.updateAutoRedialPhase(
                                AutoRedialStateMachine.startCountdown(
                                    targetNumber = session.phoneNumber,
                                    maxAttempts = maxRedialAttempts,
                                    delaySeconds = redialDelaySeconds,
                                    attempt = 1
                                )
                            )
                            redialTickSeed++
                        },
                        onCallNow = {
                            markUserInteracted()
                            performHaptic(HapticFeedbackConstants.VIRTUAL_KEY)
                            val current = redialPhase
                            if (current is AutoRedialPhase.CountingDown) {
                                val next = AutoRedialStateMachine.callNow(current)
                                callViewModel.updateAutoRedialPhase(next)
                                val accountHandle = callViewModel.getAutoRedialAccountHandle() ?: session.accountHandle
                                makeCall(context, current.targetNumber, accountHandle, resolvedContactId)
                            }
                        },
                        onCancel = {
                            markUserInteracted()
                            performHaptic(
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT
                                else HapticFeedbackConstants.LONG_PRESS
                            )
                            callViewModel.updateAutoRedialPhase(AutoRedialStateMachine.cancel())
                        }
                    )
                }

                // Inline Quick Call Note Card
                if (!session.isConference && session.phoneNumber.isNotBlank()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    QuickCallNoteCard(
                        noteText = noteText,
                        isEditing = isEditingNote,
                        editingText = editingNoteText,
                        hasBackdrop = hasBackdrop,
                        onStartEdit = {
                            markUserInteracted()
                            callViewModel.updateAutoRedialPhase(AutoRedialStateMachine.cancel())
                            runAfterUnlock(context) {
                                editingNoteText = noteText
                                isEditingNote = true
                            }
                        },
                        onEditingTextChange = { editingNoteText = it },
                        onCancelEdit = { isEditingNote = false },
                        onSaveEdit = {
                            val updated = editingNoteText.trim()
                            isEditingNote = false
                            noteText = updated
                            performHaptic(
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
                                else HapticFeedbackConstants.VIRTUAL_KEY
                            )
                            scope.launch(Dispatchers.IO) {
                                NoteManager.writeNote(context, resolvedName, session.phoneNumber, updated)
                                withContext(Dispatchers.Main) {
                                    context.toast(context.getString(R.string.after_call_note_saved))
                                }
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }

            // Bottom Thumb-Zone Action Deck (Samsung One UI–style)
            if (session.isConference || session.phoneNumber.isBlank()) {
                // Conference / unknown number fallback: clean Close pill
                FilledTonalButton(
                    onClick = cancelAndDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp)
                ) {
                    Text(
                        text = stringResource(R.string.close),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = if (hasBackdrop) {
                        Color.Black.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = if (hasBackdrop) {
                        BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    } else {
                        null
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AfterCallActionButton(
                            modifier = Modifier.weight(1f),
                            icon = Icons.Rounded.Call,
                            label = stringResource(R.string.call),
                            containerColor = color_call_button,
                            iconTint = Color.White,
                            labelColor = primaryTextColor,
                            onClick = {
                                markUserInteracted()
                                performHaptic(HapticFeedbackConstants.VIRTUAL_KEY)
                                callViewModel.updateAutoRedialPhase(AutoRedialPhase.Idle)
                                callViewModel.clearAfterCallSession()
                                makeCall(context, session.phoneNumber, session.accountHandle, resolvedContactId)
                            }
                        )

                        AfterCallActionButton(
                            modifier = Modifier.weight(1f),
                            icon = ImageVector.vectorResource(id = R.drawable.ic_message_filled),
                            label = stringResource(R.string.message),
                            containerColor = if (hasBackdrop) {
                                Color.White.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                            iconTint = if (hasBackdrop) Color.White else MaterialTheme.colorScheme.onPrimaryContainer,
                            labelColor = primaryTextColor,
                            onClick = {
                                markUserInteracted()
                                callViewModel.updateAutoRedialPhase(AutoRedialStateMachine.cancel())
                                runAfterUnlock(context) {
                                    messageLauncher.sendMessage(session.phoneNumber)
                                }
                            }
                        )

                        if (hasVideoApps) {
                            AfterCallActionButton(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Rounded.Videocam,
                                label = stringResource(R.string.video),
                                containerColor = if (hasBackdrop) {
                                    Color.White.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.secondaryContainer
                                },
                                iconTint = if (hasBackdrop) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
                                labelColor = primaryTextColor,
                                onClick = {
                                    markUserInteracted()
                                    callViewModel.updateAutoRedialPhase(AutoRedialStateMachine.cancel())
                                    runAfterUnlock(context) {
                                        videoLauncher.startVideoCall(session.phoneNumber)
                                    }
                                }
                            )
                        }

                        AfterCallActionButton(
                            modifier = Modifier.weight(1f),
                            icon = if (isSavedContact && resolvedContactId != null) {
                                Icons.Rounded.Person
                            } else {
                                Icons.Rounded.PersonAdd
                            },
                            label = if (isSavedContact && resolvedContactId != null) {
                                stringResource(R.string.after_call_action_contact)
                            } else {
                                stringResource(R.string.save)
                            },
                            containerColor = if (hasBackdrop) {
                                Color.White.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.tertiaryContainer
                            },
                            iconTint = if (hasBackdrop) Color.White else MaterialTheme.colorScheme.onTertiaryContainer,
                            labelColor = primaryTextColor,
                            onClick = {
                                markUserInteracted()
                                callViewModel.updateAutoRedialPhase(AutoRedialStateMachine.cancel())
                                runAfterUnlock(context) {
                                    openContactOrAdd(
                                        context = context,
                                        contactId = resolvedContactId,
                                        phoneNumber = session.phoneNumber,
                                        suggestedName = resolvedName.takeIf { it != session.phoneNumber }
                                    )
                                }
                            }
                        )

                        if (canBlockNumbers) {
                            AfterCallActionButton(
                                modifier = Modifier.weight(1f),
                                icon = Icons.Rounded.Block,
                                label = if (isNumberBlocked) {
                                    stringResource(R.string.action_unblock)
                                } else {
                                    stringResource(R.string.action_block)
                                },
                                containerColor = if (isNumberBlocked) {
                                    MaterialTheme.colorScheme.errorContainer
                                } else if (hasBackdrop) {
                                    Color.White.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                iconTint = if (isNumberBlocked) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else if (hasBackdrop) {
                                    Color.White
                                } else {
                                    MaterialTheme.colorScheme.onPrimary
                                },
                                labelColor = primaryTextColor,
                                onClick = {
                                    markUserInteracted()
                                    callViewModel.updateAutoRedialPhase(AutoRedialStateMachine.cancel())
                                    runAfterUnlock(context) {
                                        showBlockDialog = true
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showBlockDialog && session.phoneNumber.isNotBlank()) {
        val targetLabel = resolvedName.ifBlank { session.phoneNumber }
        RillDialog(
            onDismissRequest = { showBlockDialog = false },
            title = if (isNumberBlocked) {
                stringResource(R.string.unblock_number)
            } else {
                stringResource(R.string.after_call_block_confirm_title)
            },
            icon = Icons.Rounded.Block,
            iconContainerColor = MaterialTheme.colorScheme.customColors.colorDarkRed,
            iconBgContainerColor = MaterialTheme.colorScheme.customColors.colorRed,
            confirmButton = {
                TextButton(
                    onClick = {
                        showBlockDialog = false
                        val currentlyBlocked = isNumberBlocked
                        scope.launch(Dispatchers.IO) {
                            val success = if (currentlyBlocked) {
                                BlockedNumbersManager.unblock(context, session.phoneNumber)
                            } else {
                                BlockedNumbersManager.block(context, session.phoneNumber)
                            }
                            withContext(Dispatchers.Main) {
                                if (success) {
                                    isNumberBlocked = !currentlyBlocked
                                    context.toast(
                                        context.getString(
                                            if (currentlyBlocked) R.string.after_call_number_unblocked_toast
                                            else R.string.after_call_number_blocked_toast
                                        )
                                    )
                                } else {
                                    context.toast(context.getString(R.string.block_number_failed))
                                }
                            }
                        }
                    }
                ) {
                    Text(
                        text = if (isNumberBlocked) {
                            stringResource(R.string.action_unblock)
                        } else {
                            stringResource(R.string.action_block)
                        },
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showBlockDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        ) {
            Text(
                text = if (isNumberBlocked) {
                    stringResource(R.string.unblock_number_confirm, targetLabel)
                } else {
                    stringResource(R.string.after_call_block_confirm_message, targetLabel)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AutoRedialCard(
    phase: AutoRedialPhase,
    maxAttempts: Int,
    delaySeconds: Int,
    hasBackdrop: Boolean,
    onStartAutoRedial: () -> Unit,
    onCallNow: () -> Unit,
    onCancel: () -> Unit
) {
    val cardColor = when {
        phase is AutoRedialPhase.CountingDown || phase is AutoRedialPhase.DialingAttempt ->
            MaterialTheme.colorScheme.primaryContainer
        hasBackdrop -> Color.Black.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = when {
        phase is AutoRedialPhase.CountingDown || phase is AutoRedialPhase.DialingAttempt ->
            MaterialTheme.colorScheme.onPrimaryContainer
        hasBackdrop -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    val supportingColor = when {
        phase is AutoRedialPhase.CountingDown || phase is AutoRedialPhase.DialingAttempt ->
            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
        hasBackdrop -> Color.White.copy(alpha = 0.78f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = cardColor,
        border = if (hasBackdrop && phase !is AutoRedialPhase.CountingDown && phase !is AutoRedialPhase.DialingAttempt) {
            BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
        } else {
            null
        }
    ) {
        AnimatedContent(
            targetState = phase,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
            label = "autoRedialPhase"
        ) { currentPhase ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (currentPhase) {
                    is AutoRedialPhase.Idle -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Replay,
                                        contentDescription = null,
                                        tint = if (hasBackdrop) Color.White else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.after_call_auto_redial_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = contentColor
                                )
                                Text(
                                    text = stringResource(
                                        R.string.after_call_auto_redial_idle_subtitle,
                                        maxAttempts,
                                        delaySeconds
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = supportingColor
                                )
                            }
                        }

                        Button(
                            onClick = onStartAutoRedial,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(23.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.after_call_auto_redial_start),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    is AutoRedialPhase.CountingDown -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.after_call_auto_redial_countdown,
                                    currentPhase.remainingSeconds,
                                    currentPhase.attempt,
                                    currentPhase.maxAttempts
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = contentColor
                            )
                        }

                        val targetFraction = if (currentPhase.totalSeconds > 0) {
                            (currentPhase.remainingSeconds.toFloat() / currentPhase.totalSeconds.toFloat())
                                .coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val animatedFraction by animateFloatAsState(
                            targetValue = targetFraction,
                            animationSpec = tween(350),
                            label = "autoRedialBar"
                        )
                        LinearProgressIndicator(
                            progress = { animatedFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = contentColor.copy(alpha = 0.16f),
                            strokeCap = StrokeCap.Round
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onCancel,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(22.dp),
                                border = BorderStroke(1.dp, contentColor.copy(alpha = 0.35f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = contentColor
                                )
                            ) {
                                Text(
                                    text = stringResource(R.string.cancel),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Button(
                                onClick = onCallNow,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                                shape = RoundedCornerShape(22.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Call,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.after_call_auto_redial_call_now),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    is AutoRedialPhase.DialingAttempt -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = null,
                                tint = contentColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.after_call_auto_redial_dialing,
                                    currentPhase.attempt,
                                    currentPhase.maxAttempts
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = contentColor
                            )
                        }

                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = contentColor.copy(alpha = 0.16f),
                            strokeCap = StrokeCap.Round
                        )

                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp),
                            shape = RoundedCornerShape(21.dp),
                            border = BorderStroke(1.dp, contentColor.copy(alpha = 0.35f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor)
                        ) {
                            Text(
                                text = stringResource(R.string.cancel),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    is AutoRedialPhase.Completed -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = supportingColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.after_call_auto_redial_completed,
                                    currentPhase.attemptsMade
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = contentColor
                            )
                        }

                        FilledTonalButton(
                            onClick = onStartAutoRedial,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            shape = RoundedCornerShape(22.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Replay,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.try_again),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickCallNoteCard(
    noteText: String,
    isEditing: Boolean,
    editingText: String,
    hasBackdrop: Boolean,
    onStartEdit: () -> Unit,
    onEditingTextChange: (String) -> Unit,
    onCancelEdit: () -> Unit,
    onSaveEdit: () -> Unit
) {
    val cardColor = if (hasBackdrop) {
        Color.Black.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val primaryColor = if (hasBackdrop) Color.White else MaterialTheme.colorScheme.onSurface
    val secondaryColor = if (hasBackdrop) Color.White.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .then(if (!isEditing) Modifier.clickable(onClick = onStartEdit) else Modifier),
        shape = RoundedCornerShape(24.dp),
        color = cardColor,
        border = if (hasBackdrop) BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)) else null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.StickyNote2,
                    contentDescription = null,
                    tint = if (hasBackdrop) Color.White else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.call_notes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = primaryColor,
                    modifier = Modifier.weight(1f)
                )
                if (!isEditing) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = secondaryColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (isEditing) {
                OutlinedTextField(
                    value = editingText,
                    onValueChange = onEditingTextChange,
                    placeholder = {
                        Text(text = stringResource(R.string.after_call_note_placeholder))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    minLines = 2,
                    maxLines = 4
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onCancelEdit) {
                        Text(
                            text = stringResource(R.string.cancel),
                            color = secondaryColor
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onSaveEdit,
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.save),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                Text(
                    text = noteText.ifBlank { stringResource(R.string.after_call_note_placeholder) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (noteText.isBlank()) secondaryColor else primaryColor,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AfterCallActionButton(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    label: String,
    containerColor: Color,
    iconTint: Color,
    labelColor: Color,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            modifier = Modifier.size(52.dp),
            shape = CircleShape,
            color = containerColor
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun runAfterUnlock(context: Context, action: () -> Unit) {
    val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    val activity = context as? Activity
    if (km?.isKeyguardLocked == true && activity != null) {
        km.requestDismissKeyguard(
            activity,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    action()
                }
            }
        )
    } else {
        action()
    }
}

private fun openContactOrAdd(
    context: Context,
    contactId: String?,
    phoneNumber: String,
    suggestedName: String?
) {
    val intent = if (!contactId.isNullOrBlank()) {
        Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_URI, contactId)
            putExtra("contact_id", contactId)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
    } else {
        Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_INSERT
            data = ContactsContract.Contacts.CONTENT_URI
            putExtra(ContactsContract.Intents.Insert.PHONE, phoneNumber)
            if (!suggestedName.isNullOrBlank()) {
                putExtra(ContactsContract.Intents.Insert.NAME, suggestedName)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
    }
}
