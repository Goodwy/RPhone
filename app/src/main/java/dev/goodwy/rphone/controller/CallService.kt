package dev.goodwy.rphone.controller

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.DisconnectCause
import android.telecom.InCallService
import android.telecom.TelecomManager
import android.telephony.SmsManager
import android.telephony.TelephonyManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import dev.goodwy.core.R
import dev.goodwy.rphone.controller.util.AfterCallDirection
import dev.goodwy.rphone.controller.util.AfterCallEngine
import dev.goodwy.rphone.controller.util.AutoRedialPhase
import dev.goodwy.rphone.controller.util.AutoRedialStateMachine
import dev.goodwy.rphone.controller.util.BlockedNumbersManager
import dev.goodwy.rphone.controller.util.BusyModeExceptionsHelper
import dev.goodwy.rphone.controller.util.CallDisconnectSnapshot
import dev.goodwy.rphone.controller.util.DisconnectCauseCodes
import dev.goodwy.rphone.controller.util.IncomingCallDecision
import dev.goodwy.core.controller.util.PreferenceManager
import dev.goodwy.rphone.controller.util.isConference
import dev.goodwy.rphone.controller.util.toast
import dev.goodwy.rphone.feature.AppFeatures
import dev.goodwy.rphone.modal.data.AfterCallSession
import dev.goodwy.rphone.modal.data.CallerMetadata
import dev.goodwy.rphone.modal.data.SpamCategory
import dev.goodwy.rphone.modal.data.SpamVerdict
import dev.goodwy.rphone.modal.`interface`.CallSession
import dev.goodwy.rphone.modal.`interface`.ICallRepository
import dev.goodwy.rphone.modal.`interface`.IContactsRepository
import dev.goodwy.rphone.modal.repository.CallRepositoryImpl
import dev.goodwy.rphone.modal.repository.SpamRepository
import dev.goodwy.rphone.view.screen.BiometricCallActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.android.ext.android.inject
import kotlin.getValue
import kotlin.time.Duration.Companion.milliseconds

class CallService : InCallService() {

    private val preferenceManager: PreferenceManager by inject()
    private val callStateManager: CallStateManager by inject()
    private val notificationManager: CallNotificationManager by inject()
    private val flashNotificationManager: dev.goodwy.rphone.controller.sensor.FlashNotificationManager by inject()
    private val callRepository: ICallRepository by inject()
    private val contactsRepository: IContactsRepository by inject()
    private val spamRepository: SpamRepository by inject()
    private var proximityWakeLock: PowerManager.WakeLock? = null

    private data class FloatingCallMetadata(
        val contactName: String,
        val number: String,
        val photoUri: String?,
        val isSavedContact: Boolean,
        val hasUsableContactName: Boolean
    )

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val callStartTimes = mutableMapOf<Call, Long>()
    private val connectedCalls = java.util.Collections.synchronizedSet(HashSet<Call>())
    private val disconnectedAfterCallHandled = java.util.Collections.synchronizedSet(HashSet<Call>())
    private var lastFloatingCallMetadata: FloatingCallMetadata? = null
    private var notificationUpdateJobs = mutableMapOf<Call, Job>()
    private val incomingEvaluationJobs = mutableMapOf<Call, Job>()
    private val evaluatedIncomingCalls = java.util.Collections.synchronizedSet(HashSet<Call>())
    private val allowedIncomingCalls = java.util.Collections.synchronizedSet(HashSet<Call>())
    private val handledBlockedCalls = java.util.Collections.synchronizedSet(HashSet<Call>())
    private val handledSpamCalls = java.util.Collections.synchronizedSet(HashSet<Call>())
    private var lastPriorityCall: Call? = null

    // BroadcastReceiver for monitoring when the screen is locked or turned off
    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF,
                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> {
                    callRepository.currentCallSession.value?.call?.let { currentCall ->
                        updateNotification(currentCall)
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        (callRepository as? CallRepositoryImpl)?.bindService(this)

        // Register the receiver to track screen locks
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT) // Screen Unlocked
        }
        ContextCompat.registerReceiver(
            this,
            screenStateReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        serviceScope.launch {
            callRepository.isActivityVisible.collect { visible ->
                if (preferenceManager.getBoolean(PreferenceManager.KEY_PROXIMITY_DISABLE_IN_BACKGROUND, false)) {
                    // If you minimize the call, the proximity sensor is turned off
                    val activeCall = calls?.firstOrNull {
                        it.state == Call.STATE_ACTIVE || it.state == Call.STATE_DIALING
                    }
                    if (activeCall != null) {
                        if (visible && shouldUseProximity()) {
                            acquireProximityLockForService()
                        } else {
                            releaseProximityLockForService()
                        }
                    }
                }
                callRepository.currentCallSession.value?.call?.let { updateNotification(it) }
                if (visible) {
                    calls?.find { it.state == Call.STATE_RINGING }?.let { updateNotification(it) }
                }
            }
        }
        serviceScope.launch {
            callStateManager.callerMetadataMap.collect {
                callRepository.currentCallSession.value?.call?.let { currentCall ->
                    updateNotification(currentCall)
                    updateRingingAlerts()
                }
            }
        }
    }

    private fun isIncomingCall(call: Call): Boolean {
        return call.details?.callDirection == Call.Details.DIRECTION_INCOMING ||
                call.state == Call.STATE_RINGING
    }

    private fun isCallSuppressedOrPendingIncoming(call: Call): Boolean {
        if (call in handledBlockedCalls || call in handledBusyCalls || call in handledSpamCalls) return true
        if (call.state == Call.STATE_RINGING && call !in allowedIncomingCalls) return true
        return false
    }

    private fun updateRingingAlerts() {
        val ringingCall = calls?.find { it.state == Call.STATE_RINGING && it in allowedIncomingCalls }
        if (ringingCall != null) {
            flashNotificationManager.startFlashing()
        } else {
            flashNotificationManager.stopFlashing()
        }
    }

    private val callCallback = object : Call.Callback() {
        override fun onConnectionEvent(call: Call, event: String, extras: android.os.Bundle?) {
            super.onConnectionEvent(call, event, extras)
            val number = call.details?.handle?.schemeSpecificPart?.let { android.net.Uri.decode(it) } ?: ""
            if (isUssdNumber(number)) {
                val resp = extras?.let { b ->
                    b.getString("ussdResult") ?: b.getString("android.telecom.extra.ussd_message")
                    ?: b.getString("android.telephony.extra.USSD_RESPONSE")
                    ?: b.getString("response") ?: b.getString("result") ?: b.getString("data") ?: b.getString("message")
                }
                if (!resp.isNullOrBlank()) UssdRepository.post(number, resp)
            }
        }

        override fun onStateChanged(call: Call, state: Int) {
            super.onStateChanged(call, state)
            updateCallState()

            if (state == Call.STATE_RINGING && call !in allowedIncomingCalls) {
                evaluateIncomingCall(call)
                return
            }

            updateRingingAlerts()

            if (state == Call.STATE_ACTIVE) {
                connectedCalls.add(call)
                callRepository.updateAutoRedialPhase(AutoRedialStateMachine.onCallActive())
                val number = call.details?.handle?.schemeSpecificPart?.let { Uri.decode(it) }
                val direction = when (call.details?.callDirection) {
                    Call.Details.DIRECTION_INCOMING -> "IN"
                    Call.Details.DIRECTION_OUTGOING -> "OUT"
                    else -> "CALL"
                }
                AppFeatures.onCallAnswered(this@CallService, number, direction)
            }

            if (state == Call.STATE_DISCONNECTED) {
                val cause = call.details?.disconnectCause
                handleDisconnect(call, cause)
                releaseProximityLockForService(waitForNoProximity = true) // Don't turn on the screen while the phone is up to your ear

                val remaining = calls?.filter { it.state != Call.STATE_DISCONNECTED } ?: emptyList()
                if (remaining.isEmpty()) {
                    AppFeatures.onCallDisconnected(this@CallService)
                    serviceScope.launch {
                        delay(150.milliseconds)
                        val stillRemaining = calls?.filter { it.state != Call.STATE_DISCONNECTED } ?: emptyList()
                        if (stillRemaining.isEmpty()) {
                            removeForeground()
                            cancelNotification()
                        }
                    }
                }
            } else if (!isCallSuppressedOrPendingIncoming(call)) {
                updateNotification(call)
            }

            if (state == Call.STATE_ACTIVE || state == Call.STATE_DIALING) {
                acquireProximityLockForService()
            }
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            super.onDetailsChanged(call, details)
            val number = details.handle?.schemeSpecificPart?.let { android.net.Uri.decode(it) } ?: ""
            val cnam = if (details.callerDisplayNamePresentation == TelecomManager.PRESENTATION_ALLOWED) {
                details.callerDisplayName?.takeIf { it.isNotBlank() }
            } else null
            callStateManager.onNewCallReceived(number, cnam)
            updateCallState()
            updateRingingAlerts()
            if (!isCallSuppressedOrPendingIncoming(call)) {
                updateNotification(call)
            }
        }
    }

    private fun handleDisconnect(call: Call, cause: DisconnectCause?) {
        if (!disconnectedAfterCallHandled.add(call)) return

        val details = call.details
        val rawNumber = details?.handle?.schemeSpecificPart ?: ""
        val number = if (rawNumber.isNotEmpty()) Uri.decode(rawNumber) else ""
        val isConferenceCall = call.isConference()
        val isChildConferenceParticipant = call.parent != null

        val trackedStartTime = callStartTimes[call] ?: 0L
        val detailsConnectTime = details?.connectTimeMillis ?: 0L
        val effectiveConnectTime = when {
            trackedStartTime > 0L -> trackedStartTime
            detailsConnectTime > 0L -> detailsConnectTime
            else -> 0L
        }
        val wasEverConnected = call in connectedCalls || effectiveConnectTime > 0L
        val durationSeconds = if (wasEverConnected && effectiveConnectTime > 0L) {
            ((System.currentTimeMillis() - effectiveConnectTime) / 1000L).coerceAtLeast(0L)
        } else {
            0L
        }

        val wasNeverConnected = !wasEverConnected
        val isIncoming = details?.callDirection == Call.Details.DIRECTION_INCOMING
        val isOutgoing = details?.callDirection == Call.Details.DIRECTION_OUTGOING
        val isAirplane = dev.goodwy.rphone.controller.util.isAirplaneModeOn(this)
        val remainingActiveCalls = calls?.any {
            it != call && it.state != Call.STATE_DISCONNECTED && it.parent == null
        } == true

        // After-call only for the most recent priority call
        val isLastPriority = call == lastPriorityCall

        if (isLastPriority) {
            val isEmergency = number.isNotBlank() && runCatching {
                val tm = getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
                tm?.isEmergencyNumber(number) == true
            }.getOrDefault(false)

            val direction = if (isIncoming) AfterCallDirection.INCOMING else AfterCallDirection.OUTGOING
            val causeCode = cause?.code ?: DisconnectCauseCodes.UNKNOWN
            val snapshot = CallDisconnectSnapshot(
                afterCallEnabled = preferenceManager.isAfterCallScreenEnabled(),
                autoStartRedialEnabled = preferenceManager.isAfterCallAutoRedialAutoStart(),
                phoneNumber = if (isConferenceCall) "" else number,
                direction = direction,
                wasEverConnected = wasEverConnected,
                durationSeconds = durationSeconds,
                disconnectCauseCode = causeCode,
                isConference = isConferenceCall,
                isBlockedCall = call in handledBlockedCalls,
                isBusyModeRejected = call in handledBusyCalls,
                isEmergencyCall = isEmergency,
                isAirplaneMode = isAirplane,
                hasRemainingActiveCalls = remainingActiveCalls
            )
            val decision = AfterCallEngine.evaluateDisconnect(snapshot)
            val maxAttempts = preferenceManager.getRedialAttempts()
            val delaySeconds = preferenceManager.getRedialDelaySeconds()
            val nextRedialPhase = AutoRedialStateMachine.onCallDisconnected(
                current = callRepository.autoRedialPhase.value,
                number = number,
                decision = decision,
                maxAttempts = maxAttempts,
                delaySeconds = delaySeconds
            )

            if (decision.shouldShowAfterCall) {
                val metadata = getCallerMetadataFromCache(number)
                val cnam = try {
                    if (details?.callerDisplayNamePresentation == TelecomManager.PRESENTATION_ALLOWED) {
                        details.callerDisplayName?.takeIf { it.isNotBlank() }
                    } else null
                } catch (_: Exception) {
                    null
                }
                val displayName = when {
                    isConferenceCall -> getString(R.string.conference)
                    metadata?.name?.isNotBlank() == true -> metadata.name
                    !cnam.isNullOrBlank() -> cnam
                    number.isNotBlank() -> number
                    else -> getString(R.string.label_unknown_number)
                }
                val accountHandle = details?.accountHandle
                val simLabel = accountHandle?.let { handle ->
                    runCatching {
                        val telecomManager = getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                        telecomManager?.getPhoneAccount(handle)?.label?.toString()
                            ?.takeIf { it.isNotBlank() }
                            ?: getString(R.string.call_screen_sim_label, handle.id)
                    }.getOrNull()
                }

                val afterCallSession = AfterCallSession(
                    phoneNumber = if (isConferenceCall) "" else number,
                    contactName = displayName,
                    photoUri = if (isConferenceCall) null else metadata?.photoUri,
                    isSavedContact = !isConferenceCall && metadata?.isLocalContact == true,
                    hasUsableContactName = !isConferenceCall && metadata?.hasLocalName == true,
                    isConference = isConferenceCall,
                    direction = direction,
                    outcome = decision.outcome,
                    durationSeconds = durationSeconds,
                    endedAtMillis = System.currentTimeMillis(),
                    simLabel = simLabel,
                    accountHandle = accountHandle,
                    canManualAutoRedial = decision.canManualAutoRedial,
                    shouldAutoStartRedial = decision.shouldAutoStartRedial
                )

                callRepository.updateAfterCallSession(afterCallSession)
                callRepository.updateAutoRedialPhase(nextRedialPhase)
                if (nextRedialPhase is AutoRedialPhase.CountingDown) {
                    callRepository.setAutoRedialAccountHandle(accountHandle)
                }

                if (!callRepository.isActivityVisible.value) {
                    val intent = Intent(this@CallService, CallActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                        )
                        putExtra(CallActivity.EXTRA_AFTER_CALL, true)
                    }
                    try {
                        startActivity(intent)
                    } catch (_: Exception) {
                    }
                }
            } else if (!remainingActiveCalls) {
                callRepository.updateAutoRedialPhase(AutoRedialPhase.Idle)
            }
        }

        if (isOutgoing && wasNeverConnected) {
            val failMessage = when {
                dev.goodwy.rphone.controller.util.isAirplaneModeOn(this) ->
                    getString(R.string.call_failed_airplane_mode)
                cause?.code == DisconnectCause.RESTRICTED ->
                    getString(R.string.call_failed_restricted)
                cause?.code == DisconnectCause.ERROR ->
                    cause.description?.toString()?.takeIf { it.isNotBlank() } ?: getString(R.string.call_failed_generic)
                else -> null
            }
            if (failMessage != null) {
                serviceScope.launch(Dispatchers.Main) {
                    toast(failMessage, Toast.LENGTH_LONG)
                }
            }
        }

        val metadataSnapshot = getCallerMetadataFromCache(number)
        val cnamSnapshot = try {
            if (details?.callerDisplayNamePresentation == TelecomManager.PRESENTATION_ALLOWED) {
                details.callerDisplayName?.takeIf { it.isNotBlank() }
            } else null
        } catch (_: Exception) { null }

        if (isIncoming && wasNeverConnected && (cause?.code == DisconnectCause.MISSED || cause?.code == DisconnectCause.REMOTE || cause?.code == DisconnectCause.REJECTED)) {
            val isHandledSpam = call in handledSpamCalls
            serviceScope.launch {
                val isBlocked = isNumberBlocked(number) || isHandledSpam
                val showBlocked = preferenceManager.getInt(PreferenceManager.KEY_BLOCK_LOG_VISIBILITY, 0) == 1
                if (!isBlocked || showBlocked) {
                    val finalMetadata = metadataSnapshot
                        ?: withTimeoutOrNull(2000L.milliseconds) {
                            callStateManager.resolveCallerMetadata(number, cnamSnapshot)
                        }
                    val contactName = finalMetadata?.name?.takeIf { it.isNotBlank() }
                        ?: cnamSnapshot
                        ?: number.ifBlank { getString(R.string.label_unknown_number) }
                    val photoUri = finalMetadata?.photoUri
                    notificationManager.showMissedCallNotification(call, contactName, photoUri)
                }
            }
        }
    }

    private suspend fun isNumberBlocked(number: String): Boolean = withContext(Dispatchers.IO) {
        if (number.isBlank()) return@withContext false
        return@withContext try {
            BlockedNumbersManager.isBlocked(this@CallService, number)
        } catch (_: Exception) {
            false
        }
    }

    private val handledBusyCalls = java.util.Collections.synchronizedSet(HashSet<Call>())

    private fun handleBusyModeCall(call: Call, number: String) {
        if (!handledBusyCalls.add(call)) return

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                call.reject(Call.REJECT_REASON_DECLINED)
            } else {
                call.disconnect()
            }
        } catch (_: Exception) {
            try { call.disconnect() } catch (_: Exception) {}
        }

        val sentMessage =
            number.isNotBlank() && preferenceManager.getBoolean(PreferenceManager.KEY_BUSY_MODE_MESSAGE_ENABLED, false)
        if (sentMessage) {
            val busyMessage = preferenceManager.getString(
                PreferenceManager.KEY_BUSY_MODE_MESSAGE,
                null
            )?.ifBlank { null } ?: getString(R.string.busy_mode_default_message)

            sendBusySms(number, busyMessage)
        }

        serviceScope.launch(Dispatchers.Main) {
            toast(getString(if (sentMessage) R.string.busy_mode_call_rejected_sent_sms_toast else R.string.busy_mode_call_rejected_toast))
        }
    }

    private fun sendBusySms(phoneNumber: String, message: String) {
        if (phoneNumber.isBlank() || message.isBlank()) return
        try {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
                val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    getSystemService(SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }
                smsManager.sendTextMessage(phoneNumber, null, message, null, null)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun handleBlockedCall(call: Call, number: String) {
        if (!handledBlockedCalls.add(call)) return
        val method = preferenceManager.getInt(PreferenceManager.KEY_BLOCK_METHOD, 0) // 0: Decline, 1: Silent

        if (method == 0) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                call.reject(Call.REJECT_REASON_DECLINED)
            } else {
                call.disconnect()
            }
        }

        if (preferenceManager.getBoolean(PreferenceManager.KEY_BLOCK_NOTIFICATION, true)) {
            notificationManager.showBlockedNotification(number)
        }
    }

    private fun handleSpamFallbackCall(call: Call, number: String, verdict: SpamVerdict, category: SpamCategory) {
        if (!handledSpamCalls.add(call)) return

        if (verdict == SpamVerdict.DECLINE) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    call.reject(Call.REJECT_REASON_DECLINED)
                } else {
                    call.disconnect()
                }
            } catch (_: Exception) {
                try { call.disconnect() } catch (_: Exception) {}
            }
        }

        if (preferenceManager.getBoolean(PreferenceManager.KEY_SPAM_NOTIFICATION, true)) {
            notificationManager.showSpamBlockedNotification(number, spamCategoryLabel(category))
        }
    }

    private fun spamCategoryLabel(category: SpamCategory): String {
        val resId = when (category) {
            SpamCategory.TELEMARKETER -> R.string.spam_category_telemarketer
            SpamCategory.SCAM -> R.string.spam_category_scam
            SpamCategory.ROBOCALL -> R.string.spam_category_robocall
            SpamCategory.SPOOFED -> R.string.spam_category_spoofed
            SpamCategory.PRIVATE_NUMBER -> R.string.spam_category_private
            SpamCategory.UNKNOWN_CALLER -> R.string.spam_category_unknown
            SpamCategory.USER_REPORTED -> R.string.spam_category_reported
            SpamCategory.SPAM, SpamCategory.NONE -> R.string.spam_category_spam
        }
        return getString(resId)
    }

    private fun evaluateIncomingCall(call: Call) {
        if (!evaluatedIncomingCalls.add(call)) return

        incomingEvaluationJobs[call]?.cancel()
        incomingEvaluationJobs[call] = serviceScope.launch {
            val details = call.details
            val number = details?.handle?.schemeSpecificPart?.let { Uri.decode(it) } ?: ""
            val decision = withContext(Dispatchers.IO) {
                BusyModeExceptionsHelper.evaluateIncomingCall(
                    incomingNumber = number,
                    isBusyModeEnabled = preferenceManager.isBusyModeActive(),
                    exceptionContactIds = preferenceManager.getBusyModeExceptionContactIds(),
                    exceptionNumbers = preferenceManager.getBusyModeExceptionNumbers(),
                    isNumberBlocked = { num -> isNumberBlocked(num) },
                    findContactByNumber = { num -> contactsRepository.getContactByNumber(num) },
                    findContactById = { id -> contactsRepository.getContactById(id) }
                )
            }

            if (!isActive || call.state == Call.STATE_DISCONNECTED) return@launch

            when (decision) {
                IncomingCallDecision.BLOCK -> {
                    val alreadyScreenedBlock = callStateManager
                        .getRecentScreeningResult(number, requireServiceScreened = true)
                        ?.isExplicitlyBlocked == true
                    if (alreadyScreenedBlock) {
                        handledBlockedCalls.add(call)
                    } else {
                        handleBlockedCall(call, number)
                    }
                    return@launch
                }
                IncomingCallDecision.REJECT_BUSY_MODE -> {
                    handleBusyModeCall(call, number)
                    return@launch
                }
                IncomingCallDecision.ALLOW_NORMAL -> Unit
            }

            // Use existing CallScreeningService evaluation if present; otherwise run fallback local screening.
            val screenedResult = callStateManager.getRecentScreeningResult(number, requireServiceScreened = true)
            if (screenedResult != null) {
                if (screenedResult.verdict == SpamVerdict.DECLINE || screenedResult.verdict == SpamVerdict.SILENCE) {
                    handledSpamCalls.add(call)
                    if (screenedResult.verdict == SpamVerdict.DECLINE) {
                        try {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                call.reject(Call.REJECT_REASON_DECLINED)
                            } else {
                                call.disconnect()
                            }
                        } catch (_: Exception) {
                            try { call.disconnect() } catch (_: Exception) {}
                        }
                    }
                    return@launch
                }
            } else {
                val presentation = RillCallScreeningService.mapPresentation(
                    details?.handlePresentation ?: TelecomManager.PRESENTATION_ALLOWED
                )
                val stirShaken = RillCallScreeningService.mapStirShaken(details)
                val fallbackResult = withContext(Dispatchers.IO) {
                    spamRepository.evaluateIncomingCall(
                        rawNumber = number,
                        presentation = presentation,
                        stirShakenStatus = stirShaken,
                        isExplicitlyBlocked = false,
                        recordBurstAttempt = true
                    )
                }
                if (!isActive || call.state == Call.STATE_DISCONNECTED) return@launch

                callStateManager.recordSpamEvaluation(
                    number = number,
                    result = fallbackResult,
                    screenedByService = false
                )

                if (fallbackResult.verdict == SpamVerdict.DECLINE || fallbackResult.verdict == SpamVerdict.SILENCE) {
                    handleSpamFallbackCall(call, number, fallbackResult.verdict, fallbackResult.category)
                    return@launch
                }
            }

            allowedIncomingCalls.add(call)
            proceedWithAllowedCall(call)
        }
    }

    private fun proceedWithAllowedCall(call: Call) {
        updateRingingAlerts()
        updateNotification(call)

        val fullscreenCalls = preferenceManager.isAlwaysFullscreenCalls()
        if (call.state != Call.STATE_RINGING || fullscreenCalls) {
            val intent = Intent(this@CallService, CallActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            try {
                startActivity(intent)
            } catch (_: Exception) {
            }
        }
    }

    private fun getCallerMetadataFromCache(number: String): CallerMetadata? {
        if (number.isEmpty()) return null
        val decoded = Uri.decode(number)
        return callStateManager.callerMetadataMap.value[decoded]
            ?: callStateManager.callerMetadataMap.value[number]
    }

    private fun getContactNameFromCache(number: String): String {
        if (number.isEmpty()) return getString(R.string.label_unknown_number)
        val metadata = getCallerMetadataFromCache(number)
        return metadata?.name?.takeIf { it.isNotEmpty() } ?: number
    }

    private fun getContactPhotoFromCache(number: String): String? {
        return getCallerMetadataFromCache(number)?.photoUri
    }

    private fun updateCallState() {
        val callsList = calls ?: emptyList()
        callRepository.updateAllCalls(callsList)

        // To select the primary call and the "other" call, we consider only independent calls (not conference participants)
        val topLevelCalls = callsList.filter { it.parent == null }

        topLevelCalls.forEach { c ->
            if (c.state == Call.STATE_ACTIVE) {
                val detailsTime = c.details?.connectTimeMillis ?: 0L
                if (detailsTime > 0) {
                    callStartTimes[c] = detailsTime
                } else if (!callStartTimes.containsKey(c)) {
                    callStartTimes[c] = System.currentTimeMillis()
                }
            }
        }
        callStartTimes.keys.retainAll(callsList.toSet())

        val preferred = callRepository.getPreferredCall()
        if (preferred != null && (preferred !in callsList || preferred.state == Call.STATE_DISCONNECTED)) {
            callRepository.setPreferredCall(null)
        }

        val currentPreferred = callRepository.getPreferredCall()
        val activePreferred = if (currentPreferred != null &&
            currentPreferred.state != Call.STATE_DISCONNECTED &&
            currentPreferred.state != Call.STATE_HOLDING &&
            currentPreferred.parent == null
        ) currentPreferred else null

        val priorityCall = topLevelCalls.find { it.state == Call.STATE_RINGING }
            ?: activePreferred
            ?: topLevelCalls.find { it.state == Call.STATE_DIALING || it.state == Call.STATE_CONNECTING }
            ?: topLevelCalls.find { it.state == Call.STATE_ACTIVE && it.details?.hasProperty(Call.Details.PROPERTY_CONFERENCE) != true }
            ?: topLevelCalls.find { it.state == Call.STATE_ACTIVE }
            ?: topLevelCalls.find { it == preferred }
            ?: topLevelCalls.find { it.state == Call.STATE_HOLDING }
            ?: topLevelCalls.firstOrNull { it.state != Call.STATE_DISCONNECTED }

        if (priorityCall != null) {
            lastPriorityCall = priorityCall
            val connectTime = callStartTimes[priorityCall] ?: 0L
            callRepository.updateCurrentCallSession(CallSession(priorityCall, priorityCall.state, connectTimeMillis = connectTime))
        } else {
            val current = callRepository.currentCallSession.value
            if (current != null && current.state != Call.STATE_DISCONNECTED) {
                callRepository.updateCurrentCallSession(CallSession(current.call, Call.STATE_DISCONNECTED, connectTimeMillis = current.connectTimeMillis))
            } else if (current == null) {
                callRepository.updateCurrentCallSession(null)
            }
        }
    }

    private fun isDeviceLocked(): Boolean {
        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager
        return keyguardManager.isKeyguardLocked
    }

    private fun updateNotification(call: Call, forcedHigh: Boolean? = null) {
        if (isCallSuppressedOrPendingIncoming(call)) return
        notificationUpdateJobs[call]?.cancel()
        notificationUpdateJobs[call] = serviceScope.launch {
            val details = call.details ?: return@launch
            val handle = details.handle
            val number = handle?.schemeSpecificPart?.let { Uri.decode(it) } ?: ""
            val metadata = getCallerMetadataFromCache(number)
            val contactName = getContactNameFromCache(number).ifBlank { getString(R.string.label_unknown_number) }
            val photoUri = getContactPhotoFromCache(number)
            val isSavedContact = metadata?.isLocalContact == true
            val hasUsableContactName = metadata?.hasLocalName == true

            if (!isActive || call.state == Call.STATE_DISCONNECTED || isCallSuppressedOrPendingIncoming(call)) return@launch

            val callScreenVisible = callRepository.isActivityVisible.value

            val isHigh = when {
                callScreenVisible -> false
                forcedHigh != null -> forcedHigh
                else -> isDeviceLocked()
            }

            val quickNotification = notificationManager.buildCallNotification(
                call,
                contactName,
                null,
                callRepository.audioState.value,
                isHigh,
                suppressHeadsUp = callScreenVisible
            )
            if (isActive && call.state != Call.STATE_DISCONNECTED) {
                startForeground(
                    CallNotificationManager.NOTIFICATION_ID,
                    quickNotification,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
                )
            }

            if (photoUri != null) {
                val contactPhoto = notificationManager.getContactBitmap(photoUri)
                if (contactPhoto != null && isActive && call.state != Call.STATE_DISCONNECTED) {
                    val withPhoto = notificationManager.buildCallNotification(
                        call,
                        contactName,
                        contactPhoto,
                        callRepository.audioState.value,
                        isHigh,
                        suppressHeadsUp = callScreenVisible
                    )
                    if (isActive && call.state != Call.STATE_DISCONNECTED) {
                        startForeground(
                            CallNotificationManager.NOTIFICATION_ID,
                            withPhoto,
                            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
                        )
                    }
                }
            }

            // Start/stop floating bubble based on preference
            if (call.state != Call.STATE_DISCONNECTED && call.state != Call.STATE_DISCONNECTING) {
                maybeStartFloatingCall(contactName, number, photoUri, isSavedContact, hasUsableContactName)
            }
        }
    }

    private fun removeForeground() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun launchBiometricCallActivity(action: String) {
        val intent = Intent(this, BiometricCallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra("NOTIFICATION_PENDING_ACTION", action)
        }
        startActivity(intent)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        call.registerCallback(callCallback)

        val details = call.details
        val number = details?.handle?.schemeSpecificPart?.let { Uri.decode(it) } ?: ""
        val cnam = if (details?.callerDisplayNamePresentation == TelecomManager.PRESENTATION_ALLOWED) {
            details.callerDisplayName?.takeIf { it.isNotBlank() }
        } else null

        callStateManager.onNewCallReceived(number, cnam)

        // USSD / MMI outgoing calls
        val isUssd = call.state != Call.STATE_RINGING && isUssdNumber(number)
        if (isUssd) return

        val incoming = isIncomingCall(call)
        val nextRedialPhase = AutoRedialStateMachine.onCallAdded(
            current = callRepository.autoRedialPhase.value,
            addedNumber = number,
            isIncoming = incoming
        )
        callRepository.updateAutoRedialPhase(nextRedialPhase)
        callRepository.clearAfterCallSession()

        // Update call state synchronously so CallActivity sees active calls immediately
        updateCallState()

        if (incoming) {
            evaluateIncomingCall(call)
        } else {
            proceedWithAllowedCall(call)
        }

        if (call.state == Call.STATE_ACTIVE || call.state == Call.STATE_DIALING) {
            acquireProximityLockForService()
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        notificationUpdateJobs.remove(call)?.cancel()
        incomingEvaluationJobs.remove(call)?.cancel()
        evaluatedIncomingCalls.remove(call)
        allowedIncomingCalls.remove(call)
        handledBlockedCalls.remove(call)
        handledBusyCalls.remove(call)
        handledSpamCalls.remove(call)
        connectedCalls.remove(call)
        disconnectedAfterCallHandled.remove(call)
        call.unregisterCallback(callCallback)

        // If the call being deleted is the same one for which a floating window was launched,
        // we must clear the cache to allow it to be launched for the next call.
        val number = call.details?.handle?.schemeSpecificPart?.let { Uri.decode(it) } ?: ""
        val currentMetadata = lastFloatingCallMetadata
        if (currentMetadata != null && currentMetadata.number == number) {
            lastFloatingCallMetadata = null
        }

        if (call == lastPriorityCall) {
            lastPriorityCall = null
        }

        callStateManager.onCallEnded(number)
        updateCallState()
        updateRingingAlerts()

        val callsList = callRepository.allCalls.value
        if (callsList.isEmpty()) {
            serviceScope.launch {
                delay(100.milliseconds)
                if (calls.isNullOrEmpty() && callRepository.allCalls.value.isEmpty()) {
                    callRepository.updateCurrentCallSession(null)
                    removeForeground()
                    cancelNotification()
                }
            }
        } else {
            callRepository.currentCallSession.value?.call?.let { updateNotification(it) }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        callRepository.updateAudioState(audioState)
        callRepository.currentCallSession.value?.call?.let { updateNotification(it) }
        val hasActiveCall = calls?.any {
            it.state == Call.STATE_ACTIVE || it.state == Call.STATE_DIALING
        } == true
        if (hasActiveCall) {
            if (shouldUseProximity()) acquireProximityLockForService()
            else releaseProximityLockForService(waitForNoProximity = false)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "ANSWER_CALL" -> {
                val phoneNumber = callRepository.currentCallSession.value?.call?.details?.handle?.schemeSpecificPart
                if (preferenceManager.shouldGateCallWithBiometric(phoneNumber)) {
                    launchBiometricCallActivity("ANSWER")
                } else {
                    callRepository.answerCall()
                    if (isDeviceLocked() || preferenceManager.isOpenCallScreen()) {
                        val intent = Intent(this, CallActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                            putExtra("ANSWERED_FROM_NOTIFICATION", true)
                        }
                        startActivity(intent)
                    }
                }
            }
            "DECLINE_CALL" -> {
                val phoneNumber = callRepository.currentCallSession.value?.call?.details?.handle?.schemeSpecificPart
                if (preferenceManager.shouldGateCallWithBiometric(phoneNumber)) {
                    launchBiometricCallActivity("DECLINE")
                } else {
                    callRepository.declineCall()
                }
            }
            "TOGGLE_MUTE" -> callRepository.toggleMute()
            "TOGGLE_SPEAKER" -> callRepository.cycleAudioRoute()
            "NOTES_CALL"   -> {
                val name   = intent.getStringExtra("contact_name") ?: "Unknown"
                val number = intent.getStringExtra("phone_number") ?: ""
                if (android.provider.Settings.canDrawOverlays(this)) {
                    FloatingNotesService.start(this, name, number)
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun cancelNotification() {
        notificationManager.cancelNotification()
    }

    override fun onDestroy() {
        super.onDestroy()

        flashNotificationManager.close() // cancels flash job + internal scope

        try {
            unregisterReceiver(screenStateReceiver)
        } catch (_: Exception) {}

        notificationUpdateJobs.values.forEach { it.cancel() }
        notificationUpdateJobs.clear()
        incomingEvaluationJobs.values.forEach { it.cancel() }
        incomingEvaluationJobs.clear()
        evaluatedIncomingCalls.clear()
        allowedIncomingCalls.clear()
        handledBlockedCalls.clear()
        handledBusyCalls.clear()
        handledSpamCalls.clear()
        connectedCalls.clear()
        disconnectedAfterCallHandled.clear()

        (callRepository as? CallRepositoryImpl)?.unbindService()
        serviceScope.cancel()
        releaseProximityLockForService()
    }

    private fun maybeStartFloatingCall(
        contactName: String,
        number: String,
        photoUri: String?,
        isSavedContact: Boolean,
        hasUsableContactName: Boolean
    ) {
        if (!preferenceManager.getBoolean(PreferenceManager.KEY_FLOATING_CALL, false)) return
        if (!android.provider.Settings.canDrawOverlays(this)) return

        val metadata = FloatingCallMetadata(
            contactName = contactName,
            number = number,
            photoUri = photoUri,
            isSavedContact = isSavedContact,
            hasUsableContactName = hasUsableContactName
        )
        if (lastFloatingCallMetadata == metadata) return
        lastFloatingCallMetadata = metadata

        FloatingCallService.start(
            context = this,
            name = contactName,
            number = number,
            photoUri = photoUri,
            isSavedContact = isSavedContact,
            hasUsableContactName = hasUsableContactName
        )
    }

    /** Returns true for any MMI / USSD code like *124# *#06# ##002# *21*N# */
    private fun isUssdNumber(number: String): Boolean {
        if (number.isBlank()) return false
        val n = android.net.Uri.decode(number).trim()
        return (n.startsWith("*") || n.startsWith("#")) && n.endsWith("#")
    }

    private fun shouldUseProximity(): Boolean {
        if (!preferenceManager.getBoolean(PreferenceManager.KEY_PROXIMITY_SENSOR, true)) return false
        val route = callRepository.audioState.value?.route
        return route != CallAudioState.ROUTE_SPEAKER &&
                route != CallAudioState.ROUTE_BLUETOOTH &&
                route != CallAudioState.ROUTE_WIRED_HEADSET
    }

    private fun acquireProximityLockForService() {
        if (!callRepository.isActivityVisible.value) {
            releaseProximityLockForService(waitForNoProximity = false)
            return
        }
        if (shouldUseProximity()) {
            if (proximityWakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                if (pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
                    proximityWakeLock = pm.newWakeLock(
                        PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,
                        "RPhone::CallServiceProximity"
                    ).apply { setReferenceCounted(false) }
                }
            }
            proximityWakeLock?.takeIf { !it.isHeld }?.acquire(60*60*1000L /*60 minutes*/)
        } else releaseProximityLockForService()
    }

    private fun releaseProximityLockForService(waitForNoProximity: Boolean = false) {
        proximityWakeLock?.let {
            if (it.isHeld) {
                val flags = if (waitForNoProximity) {
                    PowerManager.RELEASE_FLAG_WAIT_FOR_NO_PROXIMITY
                } else 0
                it.release(flags)
            }
        }
    }
}
