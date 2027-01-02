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

import android.content.Context

/**
 * Lightweight preference store for the non-root `AudioRecord` + DSP call recorder.
 *
 * **Distribution notice:** Included exclusively in the `github` and `rustore` product flavors.
 */
class DspRecorderPreferences(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun getGainMultiplier(): Float =
        prefs.getFloat(KEY_GAIN_MULTIPLIER, CallAudioEngine.DEFAULT_GAIN_MULTIPLIER)
            .coerceIn(MIN_UI_GAIN, MAX_UI_GAIN)

    fun setGainMultiplier(gain: Float) {
        prefs.edit()
            .putFloat(KEY_GAIN_MULTIPLIER, gain.coerceIn(MIN_UI_GAIN, MAX_UI_GAIN))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "dsp_call_recorder_prefs"
        private const val KEY_ENABLED = "dsp_recorder_enabled"
        private const val KEY_GAIN_MULTIPLIER = "dsp_recorder_gain_multiplier"

        const val MIN_UI_GAIN = 1.0f
        const val MAX_UI_GAIN = 4.0f
    }
}
