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

import android.net.Uri
import android.telecom.Call
import android.telecom.InCallService
import android.util.Log

/**
 * Modular, non-UI [InCallService] that monitors call lifecycle transitions
 * (`Call.STATE_ACTIVE` -> `Call.STATE_DISCONNECTED`) and delegates recording to
 * [CallAccessibilityService] -> [CallRecordingService] (`microphone`) -> [CallAudioEngine].
 *
 * Note: When Rill Phone is set as the device's default dialer, Android binds its primary UI
 * `CallService` (`IN_CALL_SERVICE_UI=true`), which also forwards active/disconnected hooks
 * via `AppFeatures` so recording works out-of-the-box without Shizuku or `MANAGE_ONGOING_CALLS`.
 * Both entry points share [CallAccessibilityService]'s session guard to prevent duplicate starts.
 *
 * **Distribution notice:** Included exclusively in the `github` and `rustore` product flavors
 * (excluded from Google Play, F-Droid, and IzzyOnDroid).
 */
class MyInCallService : InCallService() {

    companion object {
        private const val TAG = "MyInCallService"
    }

    private val trackedCalls = mutableSetOf<Call>()

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            super.onStateChanged(call, state)
            handleCallStateChange(call, state)
        }
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        trackedCalls.add(call)
        call.registerCallback(callCallback)

        // Handle calls that are already active when the service binds
        if (call.state == Call.STATE_ACTIVE) {
            handleCallStateChange(call, Call.STATE_ACTIVE)
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        call.unregisterCallback(callCallback)
        trackedCalls.remove(call)

        if (!hasRemainingActiveCall(excluding = call)) {
            Log.d(TAG, "Last call removed; stopping call recording")
            CallAccessibilityService.stopCallRecording(this)
        }
    }

    private fun handleCallStateChange(call: Call, state: Int) {
        when (state) {
            Call.STATE_ACTIVE -> {
                val number = extractPhoneNumber(call)
                val direction = when (call.details?.callDirection) {
                    Call.Details.DIRECTION_INCOMING -> "IN"
                    Call.Details.DIRECTION_OUTGOING -> "OUT"
                    else -> "CALL"
                }
                Log.i(TAG, "Call STATE_ACTIVE detected (direction=$direction); triggering recorder")
                CallAccessibilityService.startCallRecording(
                    fallbackContext = this,
                    phoneNumber = number,
                    direction = direction,
                )
            }

            Call.STATE_DISCONNECTED -> {
                if (!hasRemainingActiveCall(excluding = call)) {
                    Log.i(TAG, "Call STATE_DISCONNECTED (no remaining calls); stopping recorder")
                    CallAccessibilityService.stopCallRecording(this)
                }
            }
        }
    }

    private fun hasRemainingActiveCall(excluding: Call): Boolean {
        val allCalls = calls ?: trackedCalls
        return allCalls.any {
            it != excluding &&
                it.state != Call.STATE_DISCONNECTED &&
                it.state != Call.STATE_DISCONNECTING
        }
    }

    private fun extractPhoneNumber(call: Call): String? {
        val raw = call.details?.handle?.schemeSpecificPart ?: return null
        return runCatching { Uri.decode(raw) }.getOrDefault(raw).takeIf { it.isNotBlank() }
    }

    override fun onDestroy() {
        trackedCalls.forEach { call ->
            runCatching { call.unregisterCallback(callCallback) }
        }
        trackedCalls.clear()
        CallAccessibilityService.stopCallRecording(applicationContext)
        super.onDestroy()
    }
}
