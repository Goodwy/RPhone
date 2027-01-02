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
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.goodwy.rphone.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Dedicated microphone foreground service (`foregroundServiceType="microphone"`) that hosts
 * [CallAudioEngine] during active calls.
 *
 * Launched via [CallAccessibilityService] so Android 10–15+ background microphone start
 * restrictions are satisfied without Root, Shizuku, or Wireless Debugging.
 *
 * **Distribution notice:** Included exclusively in the `github` and `rustore` product flavors
 * (excluded from Google Play, F-Droid, and IzzyOnDroid).
 */
class CallRecordingService : Service() {

    companion object {
        private const val TAG = "CallRecordingService"

        const val ACTION_START = "dev.goodwy.rphone.recorder.ACTION_START_AUDIO_RECORD"
        const val ACTION_STOP = "dev.goodwy.rphone.recorder.ACTION_STOP_AUDIO_RECORD"

        const val EXTRA_PHONE_NUMBER = "extra_phone_number"
        const val EXTRA_DIRECTION = "extra_direction"
        const val EXTRA_GAIN_MULTIPLIER = "extra_gain_multiplier"

        private const val CHANNEL_ID = "rphone_dsp_call_recording"
        private const val NOTIFICATION_ID = 49_120

        private val _isRecordingActive = MutableStateFlow(false)
        val isRecordingActive: StateFlow<Boolean> = _isRecordingActive.asStateFlow()

        /** Safely starts [CallRecordingService] using the preferred context (ideally the active [CallAccessibilityService]). */
        fun start(
            context: Context,
            phoneNumber: String? = null,
            direction: String = "CALL",
            gainMultiplier: Float = CallAudioEngine.DEFAULT_GAIN_MULTIPLIER,
        ): Boolean {
            if (!hasRecordAudioPermission(context)) {
                Log.w(TAG, "Cannot start CallRecordingService: RECORD_AUDIO permission not granted")
                return false
            }

            val intent = Intent(context, CallRecordingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PHONE_NUMBER, phoneNumber)
                putExtra(EXTRA_DIRECTION, direction)
                putExtra(EXTRA_GAIN_MULTIPLIER, gainMultiplier)
            }

            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: IllegalStateException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    e is ForegroundServiceStartNotAllowedException
                ) {
                    Log.e(
                        TAG,
                        "OS blocked microphone FGS start from background (is AccessibilityService active?): ${e.message}"
                    )
                } else {
                    Log.e(TAG, "Failed to start CallRecordingService: ${e.message}", e)
                }
                false
            } catch (e: SecurityException) {
                Log.e(TAG, "SecurityException starting microphone FGS: ${e.message}", e)
                false
            }
        }

        fun stop(context: Context) {
            try {
                val intent = Intent(context, CallRecordingService::class.java).apply {
                    action = ACTION_STOP
                }
                context.startService(intent)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to deliver ACTION_STOP to CallRecordingService: ${e.message}")
                runCatching { context.stopService(Intent(context, CallRecordingService::class.java)) }
            }
        }

        private fun hasRecordAudioPermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
    }

    private lateinit var audioEngine: CallAudioEngine

    override fun onCreate() {
        super.onCreate()
        audioEngine = CallAudioEngine(applicationContext)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> handleStart(intent)
            ACTION_STOP -> handleStopAndFinish()
            else -> {
                if (!audioEngine.isRecording) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun handleStart(intent: Intent) {
        if (!hasRecordAudioPermission(this)) {
            Log.e(TAG, "RECORD_AUDIO denied; stopping CallRecordingService")
            stopSelf()
            return
        }

        val phoneNumber = intent.getStringExtra(EXTRA_PHONE_NUMBER)
        val direction = intent.getStringExtra(EXTRA_DIRECTION) ?: "CALL"
        val gain = intent.getFloatExtra(
            EXTRA_GAIN_MULTIPLIER,
            CallAudioEngine.DEFAULT_GAIN_MULTIPLIER,
        )

        val notification = buildNotification(phoneNumber)
        if (!promoteToForeground(notification)) {
            stopSelf()
            return
        }

        if (audioEngine.isRecording) {
            Log.d(TAG, "CallAudioEngine already recording; ignoring duplicate start")
            return
        }

        val started = audioEngine.start(
            phoneNumber = phoneNumber,
            direction = direction,
            config = CallAudioEngine.Config(
                gainMultiplier = gain,
                enableAgc = true,
                enableNoiseSuppressor = true,
                enableSoftLimiter = true,
            ),
        )

        _isRecordingActive.value = started
        if (!started) {
            Log.e(TAG, "CallAudioEngine failed to start; stopping foreground service")
            stopForegroundAndSelf()
        }
    }

    private fun handleStopAndFinish() {
        audioEngine.stop()
        _isRecordingActive.value = false
        stopForegroundAndSelf()
    }

    private fun promoteToForeground(notification: Notification): Boolean {
        return try {
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgType)
            true
        } catch (e: SecurityException) {
            Log.e(TAG, "Missing microphone FGS permission or while-in-use state: ${e.message}", e)
            false
        } catch (e: IllegalStateException) {
            Log.e(TAG, "Cannot promote service to microphone foreground: ${e.message}", e)
            false
        }
    }

    private fun stopForegroundAndSelf() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.dsp_recorder_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.dsp_recorder_channel_description)
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(phoneNumber: String?): Notification {
        val stopIntent = Intent(this, CallRecordingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            0,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val contentText = if (!phoneNumber.isNullOrBlank()) {
            getString(R.string.dsp_recorder_notification_text_with_number, phoneNumber)
        } else {
            getString(R.string.dsp_recorder_notification_text)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(getString(R.string.dsp_recorder_notification_title))
            .setContentText(contentText)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.dsp_recorder_action_stop),
                stopPendingIntent,
            )
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        runCatching { audioEngine.stop() }
        _isRecordingActive.value = false
        super.onDestroy()
    }
}
