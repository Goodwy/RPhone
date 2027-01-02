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

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Privacy-preserving [AccessibilityService] used strictly to grant background
 * `foregroundServiceType="microphone"` launch eligibility on Android 10–15+ without
 * Root, Shizuku, or Wireless Debugging.
 *
 * Security & privacy design:
 * - Does **NOT** inspect window hierarchies, screen text, keystrokes, or notifications
 *   (`android:canRetrieveWindowContent="false"` in `accessibility_service_config.xml`).
 * - Acts solely as a lifecycle anchor so [CallRecordingService] can be started automatically
 *   when [MyInCallService] or `CallService` detects `Call.STATE_ACTIVE`.
 *
 * **Distribution notice:** Included exclusively in the `github` and `rustore` product flavors
 * (excluded from Google Play, F-Droid, and IzzyOnDroid).
 * Google Play prohibits using `AccessibilityService` for call recording.
 */
class CallAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "CallAccessibilitySvc"

        @Volatile
        private var instanceRef: WeakReference<CallAccessibilityService>? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val sessionTriggered = AtomicBoolean(false)

        /** Returns the currently bound [CallAccessibilityService], or `null` if disabled by the user. */
        val instance: CallAccessibilityService?
            get() = instanceRef?.get()

        /** Returns `true` when the user has enabled this AccessibilityService in System Settings. */
        fun isServiceEnabled(): Boolean = instanceRef?.get() != null && _isConnected.value

        /**
         * Triggers [CallRecordingService] when a call becomes active (`Call.STATE_ACTIVE`).
         *
         * Uses the bound [CallAccessibilityService] context whenever available so Android 10–15+
         * recognizes the active accessibility exemption when starting a `microphone` FGS.
         * Guarded with [sessionTriggered] to avoid duplicate starts if both `CallService` and
         * [MyInCallService] observe the same active call.
         */
        fun startCallRecording(
            fallbackContext: Context,
            phoneNumber: String? = null,
            direction: String = "CALL",
            gainMultiplier: Float? = null,
        ): Boolean {
            val prefs = DspRecorderPreferences(fallbackContext)
            if (!prefs.isEnabled()) {
                Log.d(TAG, "Non-root DSP call recorder is turned OFF in settings; skipping")
                return false
            }

            val resolvedGain = gainMultiplier ?: prefs.getGainMultiplier()

            val activeService = instanceRef?.get()
            if (activeService == null) {
                Log.w(TAG, "CallAccessibilityService is not enabled; skipping DSP AudioRecord start")
                return false
            }

            if (!sessionTriggered.compareAndSet(false, true)) {
                Log.d(TAG, "Recording already triggered for the current call session")
                return false
            }

            val started = CallRecordingService.start(
                context = activeService,
                phoneNumber = phoneNumber,
                direction = direction,
                gainMultiplier = resolvedGain,
            )
            if (!started) {
                sessionTriggered.set(false)
                // Attempt fallback with provided context if service context failed unexpectedly
                Log.w(TAG, "Primary AccessibilityService launch failed; attempting fallback context")
                val fallbackStarted = CallRecordingService.start(
                    context = fallbackContext,
                    phoneNumber = phoneNumber,
                    direction = direction,
                    gainMultiplier = resolvedGain,
                )
                if (fallbackStarted) {
                    sessionTriggered.set(true)
                }
                return fallbackStarted
            }
            return true
        }

        /**
         * Stops [CallRecordingService] when all active calls reach `Call.STATE_DISCONNECTED`.
         */
        fun stopCallRecording(fallbackContext: Context) {
            sessionTriggered.set(false)
            val targetContext = instanceRef?.get() ?: fallbackContext
            CallRecordingService.stop(targetContext)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        _isConnected.value = true
        Log.i(TAG, "CallAccessibilityService connected (GitHub & RuStore DSP recorder ready)")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally no-op: call state is driven by InCallService callbacks,
        // so this service never reads screen content or user input.
    }

    override fun onInterrupt() {
        Log.w(TAG, "CallAccessibilityService interrupted by system")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Log.i(TAG, "CallAccessibilityService unbound")
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    private fun teardown() {
        if (sessionTriggered.getAndSet(false)) {
            runCatching { CallRecordingService.stop(applicationContext) }
        }
        _isConnected.value = false
        if (instanceRef?.get() === this) {
            instanceRef = null
        }
    }
}
