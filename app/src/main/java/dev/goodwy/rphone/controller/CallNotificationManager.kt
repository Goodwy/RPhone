package dev.goodwy.rphone.controller

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.content.Context.NOTIFICATION_SERVICE
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.TelecomManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.net.toUri
import kotlinx.coroutines.withContext
import dev.goodwy.rphone.MainActivity
import dev.goodwy.core.R
import dev.goodwy.core.controller.util.PreferenceManager
import androidx.core.graphics.createBitmap
import dev.goodwy.rphone.darkNotificationColor
import dev.goodwy.rphone.lightNotificationColor

class CallNotificationManager(
    private val context: Context,
    private val preferenceManager: PreferenceManager
) {
    companion object {
        const val CHANNEL_ID_LOW = "call_channel_low"
        const val CHANNEL_ID_HIGH = "call_channel_high"
        const val INCOMING_CHANNEL_ID = "incoming_call_channel_v3"
        const val FULLSCREEN_INCOMING_CHANNEL_ID = "fullscreen_incoming_call_channel_v3"
        const val MISSED_CHANNEL_ID = "missed_call_channel_v3"
        const val SILENT_CHANNEL_ID = "silent_call_channel_v3"
        const val BLOCKED_SILENT_CHANNEL_ID = "blocked_call_silent_v1"
        const val NOTIFICATION_ID = 101
    }

    // Repository of active missed call notifications
    private val activeMissedCallIds = mutableSetOf<Int>()
    private val createdChannels = mutableSetOf<String>()

    fun clearAllMissedCallNotifications(context: Context) {
        val notificationManager = context.getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        // We delete all the IDs that we have saved
        activeMissedCallIds.forEach { id ->
            notificationManager.cancel(id)
        }
        // WeвЂ™re clearing the list so we donвЂ™t delete them again
        activeMissedCallIds.clear()
    }

    private val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun ensureChannel(channelId: String) {
        if (createdChannels.contains(channelId)) return

        val channel = when (channelId) {
            SILENT_CHANNEL_ID -> NotificationChannel(
                SILENT_CHANNEL_ID,
                context.getString(R.string.notif_channel_silent_in_call),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            FULLSCREEN_INCOMING_CHANNEL_ID -> NotificationChannel(
                FULLSCREEN_INCOMING_CHANNEL_ID,
                context.getString(R.string.notif_channel_fullscreen_incoming_calls),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(true)
                setBypassDnd(true)
            }
            INCOMING_CHANNEL_ID -> NotificationChannel(
                INCOMING_CHANNEL_ID,
                context.getString(R.string.notif_channel_incoming_calls),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(true)
                setBypassDnd(true)
            }
            CHANNEL_ID_HIGH -> NotificationChannel(
                CHANNEL_ID_HIGH,
                context.getString(R.string.notif_channel_locked_screen_incoming_calls),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(false)
            }
            MISSED_CHANNEL_ID -> NotificationChannel(
                MISSED_CHANNEL_ID,
                context.getString(R.string.notif_channel_missed_calls),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(true)
                setShowBadge(true)
            }
            BLOCKED_SILENT_CHANNEL_ID -> NotificationChannel(
                BLOCKED_SILENT_CHANNEL_ID,
                context.getString(R.string.notif_channel_blocked_calls_silent),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                setShowBadge(true)
            }
            else -> NotificationChannel(
                CHANNEL_ID_LOW,
                context.getString(R.string.notif_channel_outgoing_calls),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(false)
                setShowBadge(false)
            }
        }
        notificationManager.createNotificationChannel(channel)
        createdChannels.add(channelId)
    }

    fun buildCallNotification(
        call: Call,
        contactName: String,
        contactPhoto: Bitmap?,
        audioState: CallAudioState?,
        high: Boolean = false,
        suppressHeadsUp: Boolean = false
    ): Notification {
        val fullscreenCalls = preferenceManager.isAlwaysFullscreenCalls()
        val isColorizedCallNotification = preferenceManager.isColorizedCallNotification()
        val isRinging = call.state == Call.STATE_RINGING

        val channelIdToUse: String = when {
            suppressHeadsUp -> SILENT_CHANNEL_ID
            isRinging && fullscreenCalls -> FULLSCREEN_INCOMING_CHANNEL_ID
            isRinging -> INCOMING_CHANNEL_ID
            high -> CHANNEL_ID_HIGH
            else -> CHANNEL_ID_LOW
        }

        ensureChannel(channelIdToUse)

        // Removed contactPhoto = getContactBitmap(photoUri) - handled via parameter

        val telecomManager = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        val accountHandle = call.details.accountHandle
        val simLabel = accountHandle?.let {
            try {
                telecomManager.getPhoneAccount(it)?.label?.toString()
            } catch (_: SecurityException) { null }
        }

        val fullScreenIntent = Intent(context, CallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            if (isRinging) call.hashCode() else 0,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val answerIntent = Intent(context, CallService::class.java).apply { action = "ANSWER_CALL" }
        val answerPendingIntent = PendingIntent.getService(context, 1, answerIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val declineIntent = Intent(context, CallService::class.java).apply { action = "DECLINE_CALL" }
        val declinePendingIntent = PendingIntent.getService(context, 2, declineIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val speakerIntent = Intent(context, CallService::class.java).apply { action = "TOGGLE_SPEAKER" }
        val speakerPendingIntent = PendingIntent.getService(context, 4, speakerIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val muteIntent = Intent(context, CallService::class.java).apply { action = "TOGGLE_MUTE" }
        val mutePendingIntent = PendingIntent.getService(context, 5, muteIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val isMuted = audioState?.isMuted ?: false
        val audioRoute = audioState?.route ?: CallAudioState.ROUTE_EARPIECE
        val audioLabel = when (audioRoute) {
            CallAudioState.ROUTE_SPEAKER -> context.getString(R.string.audio_route_speaker)
            CallAudioState.ROUTE_BLUETOOTH -> {
                try {
                    audioState?.activeBluetoothDevice?.name ?: context.getString(R.string.audio_route_bluetooth)
                } catch (_: SecurityException) {
                    context.getString(R.string.audio_route_bluetooth)
                }
            }
            CallAudioState.ROUTE_WIRED_HEADSET -> context.getString(R.string.audio_route_headset)
            else -> context.getString(R.string.audio_route_handset)
        }

        val contentText = buildString {
            if (call.state == Call.STATE_RINGING) append(context.getString(R.string.call_status_incoming)) else append(context.getString(R.string.notif_active_call))
            if (!simLabel.isNullOrEmpty()) {
                append(" ")
                append(context.getString(R.string.notif_via_sim, simLabel))
            }
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val roundedPhoto = contactPhoto?.let { getRoundedBitmap(it) }
            val personBuilder = Person.Builder()
                .setName(contactName)
                .setImportant(true)
                .setKey("call:${call.details.handle?.schemeSpecificPart ?: contactName}")
            if (roundedPhoto != null) {
                personBuilder.setIcon(Icon.createWithBitmap(roundedPhoto))
            }
            val person = personBuilder.build()

            val builder = Notification.Builder(context, channelIdToUse)
                .setSmallIcon(R.drawable.ic_phone)
                .setContentTitle(contactName)
                .setContentText(contentText)
                .setContentIntent(fullScreenPendingIntent)
                .setOngoing(true)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                .addPerson(person)
                .setCategory(Notification.CATEGORY_CALL)
                .setStyle(
                    if (isRinging) Notification.CallStyle.forIncomingCall(person, declinePendingIntent, answerPendingIntent)
                    else Notification.CallStyle.forOngoingCall(person, declinePendingIntent)
                )

            if (isColorizedCallNotification) {
                val notificationColor = getNotificationColor()
                builder.setColorized(true)
                builder.setColor(notificationColor)
            } else {
                builder.setColorized(false)
            }

            if (roundedPhoto != null) {
                builder.setLargeIcon(roundedPhoto)
            }

            if (suppressHeadsUp) {
                builder.setOnlyAlertOnce(true)
            } else {
                builder.setOnlyAlertOnce(!isRinging)
                if (isRinging) {
                    builder.setFullScreenIntent(fullScreenPendingIntent, true)
                }
            }

            if (call.state == Call.STATE_RINGING && !suppressHeadsUp) {
                builder.setUsesChronometer(false)
                builder.setShowWhen(false)
            } else {
                val connectTime = call.details.connectTimeMillis
                if (call.state == Call.STATE_ACTIVE && connectTime > 0) {
                    builder.setWhen(connectTime)
                    builder.setUsesChronometer(true)
                    builder.setShowWhen(true)
                } else {
                    builder.setUsesChronometer(false)
                    builder.setShowWhen(false)
                }
            }

            if (call.state != Call.STATE_RINGING) {
                builder.addAction(
                    Notification.Action.Builder(
                        Icon.createWithResource(context, R.drawable.ic_notif_speaker),
                        audioLabel,
                        speakerPendingIntent
                    ).build()
                )
                builder.addAction(
                    Notification.Action.Builder(
                        Icon.createWithResource(context, if (isMuted) R.drawable.ic_notif_mic_off else R.drawable.ic_notif_mic_on),
                        if (isMuted) context.getString(R.string.unmute) else context.getString(R.string.mute),
                        mutePendingIntent
                    ).build()
                )
            }
            builder.build()
        } else {
            val personBuilder = androidx.core.app.Person.Builder()
                .setName(contactName)
                .setImportant(true)
                .setKey("call:${call.details.handle?.schemeSpecificPart ?: contactName}")
            if (contactPhoto != null) {
                personBuilder.setIcon(IconCompat.createWithBitmap(contactPhoto))
            }
            val person = personBuilder.build()

            val builder = NotificationCompat.Builder(context, channelIdToUse)
                .setSmallIcon(R.drawable.ic_phone)
                .setContentTitle(contactName)
                .setContentText(contentText)
                .setContentIntent(fullScreenPendingIntent)
                .setOngoing(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setAutoCancel(false)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setLargeIcon(contactPhoto)
                .setStyle(
                    if (isRinging) NotificationCompat.CallStyle.forIncomingCall(person, declinePendingIntent, answerPendingIntent)
                    else NotificationCompat.CallStyle.forOngoingCall(person, declinePendingIntent)
                )

            if (isColorizedCallNotification) {
                val notificationColor = getNotificationColor()
                builder.setColorized(true)
                builder.setColor(notificationColor)
            } else {
                builder.setColorized(false)
            }

            if (suppressHeadsUp) {
                builder.setPriority(NotificationCompat.PRIORITY_LOW)
                builder.setSilent(true)
                builder.setOnlyAlertOnce(true)
            } else {
                builder.setPriority(NotificationCompat.PRIORITY_MAX)
                builder.setFullScreenIntent(fullScreenPendingIntent, true)
                builder.setSilent(call.state != Call.STATE_RINGING)
                builder.setOnlyAlertOnce(!isRinging)
                builder.setDefaults(if (isRinging) NotificationCompat.DEFAULT_ALL else 0)
            }

            if (call.state == Call.STATE_ACTIVE) {
                val connectTime = call.details.connectTimeMillis
                if (connectTime > 0) {
                    builder.setWhen(connectTime)
                    builder.setUsesChronometer(true)
                    builder.setShowWhen(true)
                } else {
                    builder.setUsesChronometer(false)
                    builder.setShowWhen(false)
                }
            } else {
                builder.setUsesChronometer(false)
                builder.setShowWhen(false)
            }

            if (call.state != Call.STATE_RINGING) {
                builder.addAction(
                    R.drawable.ic_notif_speaker,
                    audioLabel,
                    speakerPendingIntent
                )
                builder.addAction(
                    if (isMuted) R.drawable.ic_notif_mic_off else R.drawable.ic_notif_mic_on,
                    if (isMuted) context.getString(R.string.unmute) else context.getString(R.string.mute),
                    mutePendingIntent
                )
            }
            builder.build()
        }
    }

    fun cancelNotification() {
        notificationManager.cancel(NOTIFICATION_ID)
    }

    fun showBlockedNotification(number: String) {
        ensureChannel(BLOCKED_SILENT_CHANNEL_ID)
        val builder = NotificationCompat.Builder(context, BLOCKED_SILENT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_phone_missed)
            .setContentTitle(context.getString(R.string.notif_blocked_call_title))
            .setContentText(context.getString(R.string.notif_blocked_call_text, number))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setSilent(true)

        notificationManager.notify(number.hashCode(), builder.build())
    }

    fun showSpamBlockedNotification(number: String, categoryLabel: String) {
        ensureChannel(CHANNEL_ID_LOW)
        val displayNum = number.ifBlank { context.getString(R.string.label_unknown) }
        val builder = NotificationCompat.Builder(context, CHANNEL_ID_LOW)
            .setSmallIcon(R.drawable.ic_phone_missed)
            .setContentTitle(context.getString(R.string.notif_spam_call_title))
            .setContentText(context.getString(R.string.notif_spam_call_text, displayNum, categoryLabel))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)

        notificationManager.notify(("spam_" + displayNum).hashCode(), builder.build())
    }

    suspend fun getContactBitmap(photoUri: String?): Bitmap? = withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (photoUri == null) return@withContext null
        try {
            val uri = photoUri.toUri()
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                BitmapFactory.decodeStream(inputStream)
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun showMissedCallNotification(
        call: Call,
        contactName: String,
        photoUri: String?
    ) {
        // Use the shared ensureChannel() so the channel is only created once.
        ensureChannel(MISSED_CHANNEL_ID)

        val handle = call.details.handle
        val number = handle?.schemeSpecificPart ?: ""

        val safeName = contactName.ifBlank { context.getString(R.string.label_unknown_number) }
        val contactPhoto = getContactBitmap(photoUri)
        val notificationId = number.hashCode()
        activeMissedCallIds.add(notificationId)

        val intent = Intent(context, MainActivity::class.java).apply {
            action = "dev.goodwy.rphone.ACTION_VIEW_RECENTS"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(context, 10, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val callActionIntent = Intent(context, NotificationActivity::class.java).apply {
            action = NotificationActivity.ACTION_CALL
            putExtra(NotificationActivity.EXTRA_NUMBER, number)
        }
        val callPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            callActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val smsActionIntent = Intent(context, NotificationActivity::class.java).apply {
            action = NotificationActivity.ACTION_SMS
            putExtra(NotificationActivity.EXTRA_NUMBER, number)
        }
        val smsPendingIntent = PendingIntent.getActivity(
            context,
            notificationId + 1,
            smsActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val personBuilder = androidx.core.app.Person.Builder()
            .setName(safeName)
            .setImportant(true)
            .setKey("call:${call.details.handle?.schemeSpecificPart ?: safeName}")

        if (contactPhoto != null) {
            personBuilder.setIcon(IconCompat.createWithBitmap(contactPhoto))
        }
        val person = personBuilder.build()

        val builder = NotificationCompat.Builder(context,
            MISSED_CHANNEL_ID
        )
            .setSmallIcon(R.drawable.ic_phone_missed)
//            .setContentTitle(getString(R.string.notif_missed_call_title))
//            .setContentText(missedCallText)
            .setLargeIcon(contactPhoto)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
//            .setColorized(false)
//            .setColor(ContextCompat.getColor(context, android.R.color.system_neutral1_100))
            .setStyle(
                NotificationCompat.MessagingStyle(person)
                    .addMessage(
                        NotificationCompat.MessagingStyle.Message(
                            context.getString(R.string.notif_missed_call_title),
                            System.currentTimeMillis(),
                            person
                        )
                    )
                    .setGroupConversation(false)
            )
            .addAction(
                NotificationCompat.Action.Builder(
                    R.drawable.ic_widget_call,
                    context.getString(R.string.notif_call_back),
                    callPendingIntent
                ).build()
            )
            .addAction(
                NotificationCompat.Action.Builder(
                    R.drawable.ic_message_filled,
                    context.getString(R.string.message),
                    smsPendingIntent
                ).build()
            )

        notificationManager.notify(notificationId, builder.build())
    }

    fun getNotificationColor(): Int {
        val isNight =
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.getColor(
                context,
                if (isNight) android.R.color.system_accent1_300 else android.R.color.system_accent1_600
            )
        } else {
            if (isNight) darkNotificationColor else lightNotificationColor
        }
    }

    private fun getRoundedBitmap(bitmap: Bitmap): Bitmap {
        val size = minOf(bitmap.width, bitmap.height)
        val output = createBitmap(size, size)
        val canvas = android.graphics.Canvas(output)

        val paint = android.graphics.Paint().apply {
            isAntiAlias = true
            shader = android.graphics.BitmapShader(bitmap, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
        }

        val radius = size / 2f
        canvas.drawCircle(radius, radius, radius, paint)
        return output
    }
}