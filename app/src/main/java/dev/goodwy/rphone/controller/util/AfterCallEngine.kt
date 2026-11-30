package dev.goodwy.rphone.controller.util

/**
 * Call direction normalized for pure-JVM post-call evaluation and UI display.
 */
enum class AfterCallDirection {
    INCOMING,
    OUTGOING
}

/**
 * User-facing call ending category shown on the After-Call summary screen.
 */
enum class AfterCallOutcome {
    COMPLETED,
    NO_ANSWER,
    BUSY,
    DECLINED,
    MISSED,
    FAILED,
    CANCELED
}

/**
 * Pure-JVM mirror of [android.telecom.DisconnectCause] integer constants so the
 * After-Call classification engine and Auto-Redial state machine can be unit-tested
 * without Android framework stubs.
 */
object DisconnectCauseCodes {
    const val UNKNOWN = 0
    const val ERROR = 1
    const val LOCAL = 2
    const val REMOTE = 3
    const val CANCELED = 4
    const val MISSED = 5
    const val REJECTED = 6
    const val BUSY = 7
    const val RESTRICTED = 8
    const val OTHER = 9
    const val CONNECTION_MANAGER_NOT_SUPPORTED = 10
    const val ANSWERED_ELSEWHERE = 11
    const val CALL_PULLED = 12
}

/**
 * Pure input snapshot captured when a call transitions to DISCONNECTED.
 */
data class CallDisconnectSnapshot(
    val afterCallEnabled: Boolean,
    val autoStartRedialEnabled: Boolean,
    val phoneNumber: String,
    val direction: AfterCallDirection,
    val wasEverConnected: Boolean,
    val durationSeconds: Long,
    val disconnectCauseCode: Int,
    val isConference: Boolean = false,
    val isBlockedCall: Boolean = false,
    val isBusyModeRejected: Boolean = false,
    val isEmergencyCall: Boolean = false,
    val isAirplaneMode: Boolean = false,
    val hasRemainingActiveCalls: Boolean = false
)

/**
 * Pure decision output from [AfterCallEngine.evaluateDisconnect].
 */
data class AfterCallDecision(
    val shouldShowAfterCall: Boolean,
    val outcome: AfterCallOutcome,
    val canManualAutoRedial: Boolean,
    val shouldAutoStartRedial: Boolean
)

/**
 * Pure-JVM state for the Auto-Redial loop shared between CallService and the After-Call UI.
 */
sealed class AutoRedialPhase {
    data object Idle : AutoRedialPhase()

    data class CountingDown(
        val targetNumber: String,
        val attempt: Int,
        val maxAttempts: Int,
        val remainingSeconds: Int,
        val totalSeconds: Int
    ) : AutoRedialPhase()

    data class DialingAttempt(
        val targetNumber: String,
        val attempt: Int,
        val maxAttempts: Int
    ) : AutoRedialPhase()

    data class Completed(
        val targetNumber: String,
        val attemptsMade: Int
    ) : AutoRedialPhase()
}

/**
 * Pure-JVM classification & eligibility engine for the After-Call page.
 */
object AfterCallEngine {

    /**
     * Returns true for MMI / USSD codes like `*124#`, `*#06#`, `##002#`, `*21*N#`.
     */
    fun isUssdOrMmi(number: String): Boolean {
        if (number.isBlank()) return false
        val trimmed = number.trim()
        return (trimmed.startsWith("*") || trimmed.startsWith("#")) && trimmed.endsWith("#")
    }

    /**
     * Strips formatting punctuation so `+1 (555) 123-4567` matches `+15551234567`.
     */
    fun normalizeNumberForMatch(number: String): String {
        return number.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
    }

    /**
     * Compares two phone numbers leniently for Auto-Redial session tracking.
     */
    fun numbersMatch(first: String, second: String): Boolean {
        val a = normalizeNumberForMatch(first)
        val b = normalizeNumberForMatch(second)
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        val digitsA = a.filter { it.isDigit() }
        val digitsB = b.filter { it.isDigit() }
        if (digitsA.length >= 7 && digitsB.length >= 7) {
            return digitsA.endsWith(digitsB) || digitsB.endsWith(digitsA)
        }
        return false
    }

    fun evaluateDisconnect(snapshot: CallDisconnectSnapshot): AfterCallDecision {
        val ussd = isUssdOrMmi(snapshot.phoneNumber)
        val connected = snapshot.wasEverConnected || snapshot.durationSeconds > 0L

        val outcome = classifyOutcome(
            direction = snapshot.direction,
            wasEverConnected = connected,
            disconnectCauseCode = snapshot.disconnectCauseCode,
            isAirplaneMode = snapshot.isAirplaneMode
        )

        val excluded = !snapshot.afterCallEnabled ||
            snapshot.isBlockedCall ||
            snapshot.isBusyModeRejected ||
            snapshot.isEmergencyCall ||
            ussd ||
            snapshot.hasRemainingActiveCalls

        val canManualAutoRedial = !excluded &&
            snapshot.direction == AfterCallDirection.OUTGOING &&
            !connected &&
            !snapshot.isConference &&
            snapshot.phoneNumber.isNotBlank() &&
            !snapshot.isAirplaneMode &&
            outcome != AfterCallOutcome.FAILED

        // Auto-start countdown only triggers for non-local unanswered outcomes (no answer / busy / declined)
        // so hanging up intentionally (LOCAL) never immediately calls the contact back.
        val isAutoRedialEligibleOutcome =
            outcome == AfterCallOutcome.NO_ANSWER ||
                outcome == AfterCallOutcome.BUSY ||
                outcome == AfterCallOutcome.DECLINED

        val shouldAutoStartRedial = canManualAutoRedial &&
            snapshot.autoStartRedialEnabled &&
            snapshot.disconnectCauseCode != DisconnectCauseCodes.LOCAL &&
            isAutoRedialEligibleOutcome

        return AfterCallDecision(
            shouldShowAfterCall = !excluded,
            outcome = outcome,
            canManualAutoRedial = canManualAutoRedial,
            shouldAutoStartRedial = shouldAutoStartRedial
        )
    }

    private fun classifyOutcome(
        direction: AfterCallDirection,
        wasEverConnected: Boolean,
        disconnectCauseCode: Int,
        isAirplaneMode: Boolean
    ): AfterCallOutcome {
        if (wasEverConnected) return AfterCallOutcome.COMPLETED

        return when (direction) {
            AfterCallDirection.INCOMING -> when (disconnectCauseCode) {
                DisconnectCauseCodes.REJECTED,
                DisconnectCauseCodes.LOCAL -> AfterCallOutcome.DECLINED
                DisconnectCauseCodes.BUSY -> AfterCallOutcome.BUSY
                DisconnectCauseCodes.ERROR,
                DisconnectCauseCodes.RESTRICTED -> AfterCallOutcome.FAILED
                DisconnectCauseCodes.ANSWERED_ELSEWHERE,
                DisconnectCauseCodes.CALL_PULLED -> AfterCallOutcome.COMPLETED
                else -> AfterCallOutcome.MISSED
            }

            AfterCallDirection.OUTGOING -> when {
                isAirplaneMode ||
                    disconnectCauseCode == DisconnectCauseCodes.ERROR ||
                    disconnectCauseCode == DisconnectCauseCodes.RESTRICTED ||
                    disconnectCauseCode == DisconnectCauseCodes.CONNECTION_MANAGER_NOT_SUPPORTED ->
                    AfterCallOutcome.FAILED
                disconnectCauseCode == DisconnectCauseCodes.BUSY -> AfterCallOutcome.BUSY
                disconnectCauseCode == DisconnectCauseCodes.REJECTED -> AfterCallOutcome.DECLINED
                disconnectCauseCode == DisconnectCauseCodes.LOCAL -> AfterCallOutcome.CANCELED
                else -> AfterCallOutcome.NO_ANSWER
            }
        }
    }
}

/**
 * Pure-JVM state machine controlling Auto-Redial countdowns, retries, and stop guards.
 */
object AutoRedialStateMachine {

    fun startCountdown(
        targetNumber: String,
        maxAttempts: Int,
        delaySeconds: Int,
        attempt: Int = 1
    ): AutoRedialPhase {
        val safeAttempts = maxAttempts.coerceAtLeast(1)
        val safeDelay = delaySeconds.coerceAtLeast(1)
        if (targetNumber.isBlank() || AfterCallEngine.isUssdOrMmi(targetNumber)) {
            return AutoRedialPhase.Idle
        }
        if (attempt > safeAttempts) {
            return AutoRedialPhase.Completed(targetNumber, safeAttempts)
        }
        return AutoRedialPhase.CountingDown(
            targetNumber = targetNumber,
            attempt = attempt,
            maxAttempts = safeAttempts,
            remainingSeconds = safeDelay,
            totalSeconds = safeDelay
        )
    }

    fun tickCountdown(current: AutoRedialPhase): AutoRedialPhase {
        if (current !is AutoRedialPhase.CountingDown) return current
        return if (current.remainingSeconds <= 1) {
            AutoRedialPhase.DialingAttempt(
                targetNumber = current.targetNumber,
                attempt = current.attempt,
                maxAttempts = current.maxAttempts
            )
        } else {
            current.copy(remainingSeconds = current.remainingSeconds - 1)
        }
    }

    fun callNow(current: AutoRedialPhase): AutoRedialPhase {
        if (current !is AutoRedialPhase.CountingDown) return current
        return AutoRedialPhase.DialingAttempt(
            targetNumber = current.targetNumber,
            attempt = current.attempt,
            maxAttempts = current.maxAttempts
        )
    }

    /**
     * Updates the redial state when Telecom reports a newly added call.
     * Preserves an active [AutoRedialPhase.DialingAttempt] when the outgoing call matches
     * the redial target, and immediately cancels on any incoming call or unrelated manual dial.
     */
    fun onCallAdded(
        current: AutoRedialPhase,
        addedNumber: String,
        isIncoming: Boolean
    ): AutoRedialPhase {
        if (isIncoming) return AutoRedialPhase.Idle
        return when (current) {
            is AutoRedialPhase.DialingAttempt -> {
                if (AfterCallEngine.numbersMatch(current.targetNumber, addedNumber)) {
                    current
                } else {
                    AutoRedialPhase.Idle
                }
            }
            is AutoRedialPhase.CountingDown -> {
                if (AfterCallEngine.numbersMatch(current.targetNumber, addedNumber)) {
                    AutoRedialPhase.DialingAttempt(
                        targetNumber = current.targetNumber,
                        attempt = current.attempt,
                        maxAttempts = current.maxAttempts
                    )
                } else {
                    AutoRedialPhase.Idle
                }
            }
            is AutoRedialPhase.Idle,
            is AutoRedialPhase.Completed -> AutoRedialPhase.Idle
        }
    }

    /**
     * Any call becoming ACTIVE completes the Auto-Redial loop cleanly.
     */
    fun onCallActive(): AutoRedialPhase = AutoRedialPhase.Idle

    /**
     * Evaluates the next Auto-Redial state when an outgoing call disconnects.
     */
    fun onCallDisconnected(
        current: AutoRedialPhase,
        number: String,
        decision: AfterCallDecision,
        maxAttempts: Int,
        delaySeconds: Int
    ): AutoRedialPhase {
        val safeAttempts = maxAttempts.coerceAtLeast(1)
        val safeDelay = delaySeconds.coerceAtLeast(1)

        if (!decision.shouldShowAfterCall || !decision.canManualAutoRedial) {
            return AutoRedialPhase.Idle
        }

        // If the user explicitly hung up (CANCELED) or the call failed / answered, stop looping.
        if (decision.outcome == AfterCallOutcome.CANCELED ||
            decision.outcome == AfterCallOutcome.COMPLETED ||
            decision.outcome == AfterCallOutcome.FAILED
        ) {
            return AutoRedialPhase.Idle
        }

        if (current is AutoRedialPhase.DialingAttempt &&
            AfterCallEngine.numbersMatch(current.targetNumber, number)
        ) {
            return if (current.attempt >= current.maxAttempts) {
                AutoRedialPhase.Completed(
                    targetNumber = number,
                    attemptsMade = current.attempt
                )
            } else {
                AutoRedialPhase.CountingDown(
                    targetNumber = number,
                    attempt = current.attempt + 1,
                    maxAttempts = current.maxAttempts,
                    remainingSeconds = safeDelay,
                    totalSeconds = safeDelay
                )
            }
        }

        if (decision.shouldAutoStartRedial) {
            return startCountdown(
                targetNumber = number,
                maxAttempts = safeAttempts,
                delaySeconds = safeDelay,
                attempt = 1
            )
        }

        return AutoRedialPhase.Idle
    }

    fun cancel(): AutoRedialPhase = AutoRedialPhase.Idle
}

/**
 * Pure policy controlling whether the After-Call screen's auto-close timer should run.
 */
object AfterCallTimerPolicy {
    fun shouldRunAutoClose(
        autoCloseSeconds: Int,
        userInteracted: Boolean,
        redialPhase: AutoRedialPhase
    ): Boolean {
        if (autoCloseSeconds <= 0) return false
        if (userInteracted) return false
        if (redialPhase is AutoRedialPhase.CountingDown || redialPhase is AutoRedialPhase.DialingAttempt) {
            return false
        }
        return true
    }
}
