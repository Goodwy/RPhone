package dev.goodwy.rphone.modal.data

import android.telecom.PhoneAccountHandle
import androidx.compose.runtime.Stable
import dev.goodwy.rphone.controller.util.AfterCallDirection
import dev.goodwy.rphone.controller.util.AfterCallOutcome

@Stable
data class AfterCallSession(
    val sessionId: Long = System.currentTimeMillis(),
    val phoneNumber: String,
    val contactName: String,
    val contactId: String? = null,
    val photoUri: String? = null,
    val backgroundUri: String? = null,
    val isSavedContact: Boolean = false,
    val hasUsableContactName: Boolean = false,
    val isConference: Boolean = false,
    val direction: AfterCallDirection,
    val outcome: AfterCallOutcome,
    val durationSeconds: Long,
    val endedAtMillis: Long = System.currentTimeMillis(),
    val simLabel: String? = null,
    val accountHandle: PhoneAccountHandle? = null,
    val canManualAutoRedial: Boolean = false,
    val shouldAutoStartRedial: Boolean = false
)
