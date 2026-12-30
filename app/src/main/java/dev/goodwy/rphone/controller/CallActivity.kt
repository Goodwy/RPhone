// Based on RivoPhoneApp by user-grinch (© 2025-2026 RivoPhone Project / user-grinch), GPL-3.0.
// Modified by Goodwy on 2026-11-12.
package dev.goodwy.rphone.controller

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.telecom.Call
import android.telecom.TelecomManager
import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.goodwy.core.R
import dev.goodwy.core.controller.util.PreferenceManager
import dev.goodwy.core.view.theme.Rill4Theme
import dev.goodwy.rphone.controller.util.AutoRedialPhase
import dev.goodwy.rphone.controller.util.CallBackgroundStore
import dev.goodwy.rphone.controller.util.CallingCardStore
import dev.goodwy.rphone.controller.util.CallingCardStyle
import dev.goodwy.rphone.controller.util.isConference
import dev.goodwy.rphone.liquidglass.LocalLiquidGlassBackdrop
import dev.goodwy.rphone.liquidglass.backdrops.rememberLayerBackdrop
import dev.goodwy.rphone.modal.data.getDisplayName
import dev.goodwy.rphone.modal.`interface`.CallSession
import dev.goodwy.rphone.modal.`interface`.IContactsRepository
import dev.goodwy.rphone.view.screen.AfterCallScreen
import dev.goodwy.rphone.view.screen.ExpressiveCallScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.koin.android.ext.android.inject
import kotlin.getValue
import kotlin.time.Duration.Companion.milliseconds

private data class CallIdentity(
    val number: String,
    val name: String,
    val photoUri: String?,
    val backgroundUri: String?,
    val callingCardStyle: CallingCardStyle,
    val isSavedContact: Boolean = false,
    val hasUsableContactName: Boolean = false
)

private data class CachedCallIdentity(
    val identity: CallIdentity,
    val version: Int
)

class CallActivity : FragmentActivity() { //ComponentActivity()

    private val contactsRepo: IContactsRepository by inject()
    private val preferenceManager: PreferenceManager by inject()
    private val callViewModel: CallViewModel by inject()
    private var proximityWakeLock: PowerManager.WakeLock? = null
    private val isFinishingCall = java.util.concurrent.atomic.AtomicBoolean(false)
    private val identityCache = mutableMapOf<String, CachedCallIdentity>()

    companion object {
        const val EXTRA_AFTER_CALL = "EXTRA_AFTER_CALL"

        /** FloatingCallService observes this to hide the bubble when CallActivity is visible. */
        val isInForeground = kotlinx.coroutines.flow.MutableStateFlow(false)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        turnScreenOnAndShowWhileLocked()
        super.onCreate(savedInstanceState)

        CallBackgroundStore.attach(preferenceManager)

        val telecomManager = getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        val isTelecomInCall = try {
            telecomManager?.isInCall == true
        } catch (e: SecurityException) {
            false
        }
        val hasAfterCall = callViewModel.afterCallSession.value != null

        if (!isTelecomInCall &&
            callViewModel.allCalls.value.none { it.state != Call.STATE_DISCONNECTED } &&
            callViewModel.currentCallSession.value == null &&
            !hasAfterCall
        ) {
            setShowWhenLocked(false)
            setTurnScreenOn(false)
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            finishAndRemoveTask()
            return
        }

        if (!hasAfterCall && preferenceManager.getBoolean(PreferenceManager.KEY_KEEP_SCREEN_ON, true)) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        setupProximitySensor()
        val themeMode = preferenceManager.getString(PreferenceManager.KEY_THEME_MODE, "auto") ?: "auto"
        applySystemBarStyle(
            themeMode == "dark" || themeMode == "black" ||
                    (themeMode == "auto" && isNightMode()) || (themeMode == "auto_bw" && isNightMode())
        )

        setContent {
            Rill4Theme {
                val session by callViewModel.currentCallSession.collectAsStateWithLifecycle()
                val audioState by callViewModel.audioState.collectAsStateWithLifecycle()
                val settingsState by preferenceManager.settingsChanged.collectAsStateWithLifecycle()
                val afterCallSession by callViewModel.afterCallSession.collectAsStateWithLifecycle()

                var retainedSession by remember { mutableStateOf<CallSession?>(null) }
                LaunchedEffect(session) {
                    session?.let { retainedSession = it }
                }

                val displaySession = session ?: retainedSession
                val displayCall = displaySession?.call
                val callState = session?.state
                val isShowingAfterCall = afterCallSession != null &&
                    (session == null || session?.state == Call.STATE_DISCONNECTED)

                val identity = if (!isShowingAfterCall && displayCall != null) {
                    rememberCallIdentity(displayCall, settingsState)
                } else {
                    null
                }

                val darkSystemTheme = isSystemInDarkTheme()
                val darkTheme = themeMode == "dark" || themeMode == "black" ||
                        (themeMode == "auto" && darkSystemTheme) || (themeMode == "auto_bw" && darkSystemTheme)
                val lightSystemBarIcons = darkTheme ||
                    if (isShowingAfterCall) {
                        afterCallSession?.backgroundUri != null
                    } else {
                        identity?.backgroundUri != null || identity?.photoUri != null
                    }

                DisposableEffect(lightSystemBarIcons) {
                    applySystemBarStyle(lightSystemBarIcons)
                    onDispose { }
                }

                LaunchedEffect(callState) {
                    if (callState == Call.STATE_DISCONNECTED &&
                        preferenceManager.getBoolean(PreferenceManager.KEY_VIBRATE_ON_HANGUP, false)
                    ) {
                        this@CallActivity.window?.decorView?.performHapticFeedback(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                HapticFeedbackConstants.REJECT
                            } else {
                                HapticFeedbackConstants.LONG_PRESS
                            }
                        )
                    }
                }

                LaunchedEffect(callState, settingsState, audioState, isShowingAfterCall) {
                    if (isShowingAfterCall) {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        releaseProximityLock()
                        return@LaunchedEffect
                    }

                    val keepScreenOn =
                        preferenceManager.getBoolean(PreferenceManager.KEY_KEEP_SCREEN_ON, true)
                    if (keepScreenOn) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                    when (callState) {
                        Call.STATE_ACTIVE -> {
                            if (preferenceManager.getBoolean(PreferenceManager.KEY_VIBRATE_ON_ANSWER, true)) {
                                this@CallActivity.window?.decorView?.performHapticFeedback(
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        HapticFeedbackConstants.CONFIRM
                                    } else {
                                        HapticFeedbackConstants.VIRTUAL_KEY
                                    }
                                )
                            }
                            if (preferenceManager.getBoolean(PreferenceManager.KEY_PROXIMITY_SENSOR, true)) {
                                acquireProximityLock()
                            } else {
                                releaseProximityLock()
                            }
                        }

                        Call.STATE_DIALING -> {
                            if (preferenceManager.getBoolean(PreferenceManager.KEY_PROXIMITY_SENSOR, true)) {
                                acquireProximityLock()
                            } else {
                                releaseProximityLock()
                            }
                        }

                        Call.STATE_DISCONNECTED -> {
                            releaseProximityLock()
                            delay(400.milliseconds)
                            if (callViewModel.afterCallSession.value == null) {
                                dismissCallScreen()
                            }
                        }

                        else -> releaseProximityLock()
                    }

                    if (session == null) {
                        delay(400.milliseconds)
                        if (callViewModel.allCalls.value.none { it.state != Call.STATE_DISCONNECTED } &&
                            callViewModel.afterCallSession.value == null
                        ) {
                            dismissCallScreen()
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    AnimatedContent(
                        targetState = isShowingAfterCall,
                        transitionSpec = {
                            (fadeIn(animationSpec = tween(300)) + scaleIn(initialScale = 0.96f, animationSpec = tween(300)))
                                .togetherWith(fadeOut(animationSpec = tween(250)))
                        },
                        label = "CallToAfterCall"
                    ) { showAfterCall ->
                        val activeAfterCall = afterCallSession
                        if (showAfterCall && activeAfterCall != null) {
                            AfterCallScreen(
                                session = activeAfterCall,
                                onDismiss = {
                                    callViewModel.updateAutoRedialPhase(AutoRedialPhase.Idle)
                                    callViewModel.clearAfterCallSession()
                                    dismissCallScreen()
                                }
                            )
                        } else {
                            AnimatedContent(
                                targetState = displayCall,
                                transitionSpec = {
                                    (fadeIn(animationSpec = tween(400)) + scaleIn(initialScale = 0.92f, animationSpec = tween(400)))
                                        .togetherWith(fadeOut(animationSpec = tween(300)) + scaleOut(targetScale = 0.95f, animationSpec = tween(300)))
                                },
                                label = "CallSwitch"
                            ) { targetCall ->
                                val answeredFromNotification = intent?.getBooleanExtra("ANSWERED_FROM_NOTIFICATION", false) ?: false

                                if (targetCall == null) {
                                    Box(modifier = Modifier.fillMaxSize())
                                } else {
                                    val isDisplayed = targetCall === displayCall
                                    val targetIdentity =
                                        if (isDisplayed && identity != null) {
                                            identity
                                        } else {
                                            rememberCallIdentity(targetCall, settingsState)
                                        }
                                    val targetState = if (isDisplayed) {
                                        session?.state ?: targetCall.state
                                    } else {
                                        targetCall.state
                                    }
                                    val connectTime = if (isDisplayed) {
                                        displaySession?.connectTimeMillis ?: 0L
                                    } else {
                                        targetCall.details?.connectTimeMillis ?: 0L
                                    }

                                    val liquidGlassBackdrop = rememberLayerBackdrop()
                                    CompositionLocalProvider(LocalLiquidGlassBackdrop provides liquidGlassBackdrop) {
                                        val isConference = targetCall.isConference()
                                        ExpressiveCallScreen(
                                            call = targetCall,
                                            callState = targetState,
                                            contactName = targetIdentity.name,
                                            phoneNumber = targetIdentity.number,
                                            photoUri = targetIdentity.photoUri,
                                            audioState = audioState,
                                            initialConnectTime = connectTime,
                                            backgroundUri = targetIdentity.backgroundUri,
                                            callingCardStyle = targetIdentity.callingCardStyle,
                                            skipIncomingScreen = answeredFromNotification,
                                            isConference = isConference,
                                            liquidGlassBackdrop = liquidGlassBackdrop,
                                            isSavedContact = targetIdentity.isSavedContact,
                                            hasUsableContactName = targetIdentity.hasUsableContactName
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun rememberCallIdentity(call: Call, settingsState: Int): CallIdentity {
        val context = LocalContext.current
        val unknownLabel = stringResource(R.string.label_unknown)
        val details = call.details
        val isConference = call.isConference()

        val number = remember(call, details) {
            if (isConference) "" else details?.handle?.schemeSpecificPart.orEmpty()
        }

        val cnam = remember(call.details?.callerDisplayName, call.details?.callerDisplayNamePresentation) {
            try {
                if (call.details?.callerDisplayNamePresentation == TelecomManager.PRESENTATION_ALLOWED) {
                    call.details?.callerDisplayName?.takeIf { it.isNotBlank() }
                } else null
            } catch (e: Exception) {
                null
            }
        }

        val conference = stringResource(R.string.conference)
        var identity by remember(number, cnam, unknownLabel) {
            val base = if (isConference) {
                CallIdentity(
                    number = "",
                    name = conference,
                    photoUri = null,
                    backgroundUri = null,
                    callingCardStyle = CallingCardStore.effectiveStyle(
                        context,
                        contactId = null,
                        numbers = emptyList()
                    )
                )
            } else {
                cachedIdentity(number, settingsState)
                    ?: CallIdentity(
                        number = number,
                        name = cnam ?: number.ifEmpty { unknownLabel },
                        photoUri = null,
                        backgroundUri = null,
                        callingCardStyle = CallingCardStore.effectiveStyle(
                            context,
                            contactId = null,
                            numbers = listOfNotNull(number.ifEmpty { null })
                        )
                    )
            }
            mutableStateOf(
                if (base.backgroundUri == null) {
                    base.copy(backgroundUri = CallBackgroundStore.defaultModel(context))
                } else {
                    base
                }
            )
        }

        if (isConference) {
            return identity
        }

        val displayOrder = preferenceManager.getInt(PreferenceManager.KEY_CONTACT_DISPLAY_ORDER, 0)

        LaunchedEffect(number, cnam, settingsState, displayOrder) {
            val handle = number.ifEmpty { null }

            val handleResult = CallBackgroundStore.resolveResult(context, handle, null)
            val handleBackground = handleResult.uri
            if (handleBackground != null && handleBackground != identity.backgroundUri) {
                identity = identity.copy(backgroundUri = handleBackground)
            }

            val lookup = if (handle == null) {
                null
            } else {
                withContext(Dispatchers.IO) {
                    runCatching { contactsRepo.getContactByNumber(number) }
                }
            }
            val contact = lookup?.getOrNull()
            val contactFailed = lookup?.isFailure == true

            val contactId = contact?.id?.takeIf { it.isNotBlank() }
            val idResult = if (handleBackground == null && contactId != null) {
                CallBackgroundStore.resolveResult(context, handle, contactId)
            } else {
                null
            }

            val resolvedBackground = handleBackground ?: idResult?.uri
            val resolveFailed =
                handleResult.failed || idResult?.failed == true || contactFailed
            val defaultBackground = CallBackgroundStore.defaultModelAsync(context)
            val background = resolvedBackground
                ?: identity.backgroundUri.takeIf { resolveFailed }
                ?: defaultBackground

            val localDisplayName = if (contact != null && contact.hasLocalName()) {
                getDisplayName(contact, displayOrder).takeIf { it.isNotBlank() }
            } else {
                null
            }
            val resolvedName = localDisplayName
                ?: cnam
                ?: contact?.let { getDisplayName(it, displayOrder) }?.takeIf { it.isNotBlank() }
                ?: identity.name.takeIf { contactFailed && it.isNotBlank() }
                ?: number.ifEmpty { unknownLabel }
            val isSavedContact = when {
                contact != null -> true
                contactFailed -> identity.isSavedContact
                else -> false
            }
            val hasUsableContactName = when {
                contact != null -> localDisplayName != null
                contactFailed -> identity.hasUsableContactName
                else -> false
            }

            val styleNumbers = (contact?.phoneNumbers ?: emptyList()) + listOfNotNull(
                number.ifEmpty { null }
            )
            val perContactStyle = CallingCardStore.peek(
                context = context,
                contactId = contactId,
                numbers = styleNumbers
            )
            val rawEffectiveStyle = perContactStyle
                ?: CallingCardStore.effectiveStyle(
                    context = context,
                    contactId = contactId,
                    numbers = styleNumbers
                )
            val callingCardStyle = if (resolvedBackground != null && perContactStyle == null) {
                rawEffectiveStyle.resetBackgroundTransform()
            } else {
                rawEffectiveStyle
            }

            val resolved = CallIdentity(
                number = number,
                name = resolvedName,
                photoUri = contact?.photoUri ?: identity.photoUri.takeIf { contactFailed },
                backgroundUri = background,
                callingCardStyle = callingCardStyle,
                isSavedContact = isSavedContact,
                hasUsableContactName = hasUsableContactName
            )
            cacheIdentity(number, resolved, settingsState)
            identity = resolved
        }

        return identity
    }

    private fun cachedIdentity(number: String, version: Int): CallIdentity? {
        if (number.isEmpty()) return null
        val cached = identityCache[number] ?: return null
        if (cached.version != version) return null
        return cached.identity
    }

    private fun cacheIdentity(number: String, identity: CallIdentity, version: Int) {
        identityCache.entries.removeAll { it.value.version != version }
        if (number.isEmpty()) return
        if (identityCache.size >= 20) {
            identityCache.clear()
        }
        identityCache[number] = CachedCallIdentity(identity, version)
    }

    private fun isNightMode(): Boolean {
        return (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
    }

    private fun applySystemBarStyle(lightIcons: Boolean) {
        val style = if (lightIcons) {
            SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        }
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }

    override fun onResume() {
        super.onResume()
        isInForeground.value = true
        val state = callViewModel.currentCallSession.value?.state
        if (state == Call.STATE_ACTIVE || state == Call.STATE_DIALING) {
            if (preferenceManager.getBoolean(PreferenceManager.KEY_PROXIMITY_SENSOR, true)) {
                acquireProximityLock()
            }
        }
    }

    override fun onPause() {
        super.onPause()
        isInForeground.value = false
    }

    private fun setupProximitySensor() {
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        if (powerManager.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
            proximityWakeLock = powerManager.newWakeLock(
                PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK,
                "RillPhoneApp::ProximityWakeLock"
            )
        }
    }

    override fun onDestroy() {
        releaseProximityLock()
        proximityWakeLock = null
        callViewModel.setIsActivityVisible(false)
        if (isFinishing && callViewModel.allCalls.value.none { it.state != Call.STATE_DISCONNECTED }) {
            if (callViewModel.autoRedialPhase.value is AutoRedialPhase.CountingDown) {
                callViewModel.updateAutoRedialPhase(AutoRedialPhase.Idle)
            }
            callViewModel.clearAfterCallSession()
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val hasActiveCall = callViewModel.allCalls.value.any { it.state != Call.STATE_DISCONNECTED }
        val hasAfterCall = callViewModel.afterCallSession.value != null
        if (hasActiveCall || hasAfterCall) {
            isFinishingCall.set(false)
        }
        if (hasActiveCall || intent.getBooleanExtra(EXTRA_AFTER_CALL, false)) {
            turnScreenOnAndShowWhileLocked()
        }
    }

    private fun dismissCallScreen() {
        if (isFinishingCall.getAndSet(true)) return

        if (callViewModel.allCalls.value.any { it.state != Call.STATE_DISCONNECTED } ||
            callViewModel.afterCallSession.value != null
        ) {
            isFinishingCall.set(false)
            return
        }

        setShowWhenLocked(false)
        setTurnScreenOn(false)
        window.clearFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON
        )

        finishAndRemoveTask()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        turnScreenOnAndShowWhileLocked()
    }
    private fun turnScreenOnAndShowWhileLocked() {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON)

        // We do not call `keyguardManager.requestDismissKeyguard(this, null)`
        // This causes the unlock screen to appear. The call screen should simply be displayed on top of the lock screen.
    }

    override fun onStart() {
        super.onStart()
        callViewModel.setIsActivityVisible(true)
    }

    override fun onStop() {
        super.onStop()
        callViewModel.setIsActivityVisible(false)
    }

    // Moved the logic to the CallService
    private fun acquireProximityLock() {
//        val route = callViewModel.audioState.value?.route
//        val isHandsFree = route == android.telecom.CallAudioState.ROUTE_SPEAKER ||
//                route == android.telecom.CallAudioState.ROUTE_BLUETOOTH ||
//                route == android.telecom.CallAudioState.ROUTE_WIRED_HEADSET
//
//        if (!isHandsFree && preferenceManager.getBoolean(PreferenceManager.KEY_PROXIMITY_SENSOR, true)) {
//            try {
//                proximityWakeLock?.let { if (!it.isHeld) it.acquire(60*60*1000L /* 1 hour */) }
//            } catch (e: Exception) {
//                Log.e("CallActivity", "Failed to acquire proximity lock", e)
//            }
//        } else {
//            releaseProximityLock()
//        }
    }

    // Moved the logic to the CallService
    private fun releaseProximityLock() {
//        try {
//            proximityWakeLock?.let { if (it.isHeld) it.release() }
//        } catch (e: Exception) {
//            Log.e("CallActivity", "Failed to release proximity lock", e)
//        }
    }
}