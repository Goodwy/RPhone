package dev.goodwy.rphone.controller.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AfterCallEngineTest {

    @Test
    fun evaluateDisconnect_disabledSetting_hidesAfterCallAndDisablesRedial() {
        val decision = AfterCallEngine.evaluateDisconnect(
            CallDisconnectSnapshot(
                afterCallEnabled = false,
                autoStartRedialEnabled = true,
                phoneNumber = "+15551234567",
                direction = AfterCallDirection.OUTGOING,
                wasEverConnected = false,
                durationSeconds = 0L,
                disconnectCauseCode = DisconnectCauseCodes.REMOTE
            )
        )

        assertFalse(decision.shouldShowAfterCall)
        assertFalse(decision.canManualAutoRedial)
        assertFalse(decision.shouldAutoStartRedial)
    }

    @Test
    fun evaluateDisconnect_completedOutgoingCall_showsAfterCallWithoutAutoRedial() {
        val decision = AfterCallEngine.evaluateDisconnect(
            CallDisconnectSnapshot(
                afterCallEnabled = true,
                autoStartRedialEnabled = true,
                phoneNumber = "+15551234567",
                direction = AfterCallDirection.OUTGOING,
                wasEverConnected = true,
                durationSeconds = 95L,
                disconnectCauseCode = DisconnectCauseCodes.LOCAL
            )
        )

        assertTrue(decision.shouldShowAfterCall)
        assertEquals(AfterCallOutcome.COMPLETED, decision.outcome)
        assertFalse(decision.canManualAutoRedial)
        assertFalse(decision.shouldAutoStartRedial)
    }

    @Test
    fun evaluateDisconnect_unansweredOutgoingRemote_enablesManualAndAutoStartRedial() {
        val decision = AfterCallEngine.evaluateDisconnect(
            CallDisconnectSnapshot(
                afterCallEnabled = true,
                autoStartRedialEnabled = true,
                phoneNumber = "+15551234567",
                direction = AfterCallDirection.OUTGOING,
                wasEverConnected = false,
                durationSeconds = 0L,
                disconnectCauseCode = DisconnectCauseCodes.REMOTE
            )
        )

        assertTrue(decision.shouldShowAfterCall)
        assertEquals(AfterCallOutcome.NO_ANSWER, decision.outcome)
        assertTrue(decision.canManualAutoRedial)
        assertTrue(decision.shouldAutoStartRedial)
    }

    @Test
    fun evaluateDisconnect_unansweredOutgoingBusy_classifiesBusyAndAllowsRedial() {
        val decision = AfterCallEngine.evaluateDisconnect(
            CallDisconnectSnapshot(
                afterCallEnabled = true,
                autoStartRedialEnabled = false,
                phoneNumber = "+15551234567",
                direction = AfterCallDirection.OUTGOING,
                wasEverConnected = false,
                durationSeconds = 0L,
                disconnectCauseCode = DisconnectCauseCodes.BUSY
            )
        )

        assertTrue(decision.shouldShowAfterCall)
        assertEquals(AfterCallOutcome.BUSY, decision.outcome)
        assertTrue(decision.canManualAutoRedial)
        assertFalse(decision.shouldAutoStartRedial)
    }

    @Test
    fun evaluateDisconnect_localHangupBeforeAnswer_allowsManualRedialButNeverAutoStarts() {
        val decision = AfterCallEngine.evaluateDisconnect(
            CallDisconnectSnapshot(
                afterCallEnabled = true,
                autoStartRedialEnabled = true,
                phoneNumber = "+15551234567",
                direction = AfterCallDirection.OUTGOING,
                wasEverConnected = false,
                durationSeconds = 0L,
                disconnectCauseCode = DisconnectCauseCodes.LOCAL
            )
        )

        assertTrue(decision.shouldShowAfterCall)
        assertEquals(AfterCallOutcome.CANCELED, decision.outcome)
        assertTrue(decision.canManualAutoRedial)
        assertFalse(decision.shouldAutoStartRedial)
    }

    @Test
    fun evaluateDisconnect_incomingMissedCall_showsAfterCallWithoutAutoRedial() {
        val decision = AfterCallEngine.evaluateDisconnect(
            CallDisconnectSnapshot(
                afterCallEnabled = true,
                autoStartRedialEnabled = true,
                phoneNumber = "+15551234567",
                direction = AfterCallDirection.INCOMING,
                wasEverConnected = false,
                durationSeconds = 0L,
                disconnectCauseCode = DisconnectCauseCodes.MISSED
            )
        )

        assertTrue(decision.shouldShowAfterCall)
        assertEquals(AfterCallOutcome.MISSED, decision.outcome)
        assertFalse(decision.canManualAutoRedial)
        assertFalse(decision.shouldAutoStartRedial)
    }

    @Test
    fun evaluateDisconnect_excludesBlockedBusyUssdEmergencyAndMultiCall() {
        val base = CallDisconnectSnapshot(
            afterCallEnabled = true,
            autoStartRedialEnabled = true,
            phoneNumber = "+15551234567",
            direction = AfterCallDirection.OUTGOING,
            wasEverConnected = false,
            durationSeconds = 0L,
            disconnectCauseCode = DisconnectCauseCodes.REMOTE
        )

        assertFalse(AfterCallEngine.evaluateDisconnect(base.copy(isBlockedCall = true)).shouldShowAfterCall)
        assertFalse(AfterCallEngine.evaluateDisconnect(base.copy(isBusyModeRejected = true)).shouldShowAfterCall)
        assertFalse(AfterCallEngine.evaluateDisconnect(base.copy(isEmergencyCall = true)).shouldShowAfterCall)
        assertFalse(AfterCallEngine.evaluateDisconnect(base.copy(phoneNumber = "*#06#")).shouldShowAfterCall)
        assertFalse(AfterCallEngine.evaluateDisconnect(base.copy(hasRemainingActiveCalls = true)).shouldShowAfterCall)
    }

    @Test
    fun evaluateDisconnect_airplaneModeOrError_marksFailedAndDisablesRedial() {
        val decision = AfterCallEngine.evaluateDisconnect(
            CallDisconnectSnapshot(
                afterCallEnabled = true,
                autoStartRedialEnabled = true,
                phoneNumber = "+15551234567",
                direction = AfterCallDirection.OUTGOING,
                wasEverConnected = false,
                durationSeconds = 0L,
                disconnectCauseCode = DisconnectCauseCodes.ERROR,
                isAirplaneMode = true
            )
        )

        assertTrue(decision.shouldShowAfterCall)
        assertEquals(AfterCallOutcome.FAILED, decision.outcome)
        assertFalse(decision.canManualAutoRedial)
        assertFalse(decision.shouldAutoStartRedial)
    }

    @Test
    fun autoRedialStateMachine_multiAttemptLoop_incrementsAndCompletesAtMaxAttempts() {
        val number = "+1 (555) 123-4567"
        val noAnswerDecision = AfterCallDecision(
            shouldShowAfterCall = true,
            outcome = AfterCallOutcome.NO_ANSWER,
            canManualAutoRedial = true,
            shouldAutoStartRedial = false
        )

        // Start manual auto-redial: attempt 1 of 2, 2s delay
        var phase: AutoRedialPhase = AutoRedialStateMachine.startCountdown(
            targetNumber = number,
            maxAttempts = 2,
            delaySeconds = 2
        )
        assertEquals(AutoRedialPhase.CountingDown(number, 1, 2, 2, 2), phase)

        phase = AutoRedialStateMachine.tickCountdown(phase)
        assertEquals(AutoRedialPhase.CountingDown(number, 1, 2, 1, 2), phase)

        phase = AutoRedialStateMachine.tickCountdown(phase)
        assertEquals(AutoRedialPhase.DialingAttempt(number, 1, 2), phase)

        // Telecom adds the outgoing redial call (formatted differently) -> MUST preserve DialingAttempt!
        phase = AutoRedialStateMachine.onCallAdded(phase, "+15551234567", isIncoming = false)
        assertEquals(AutoRedialPhase.DialingAttempt(number, 1, 2), phase)

        // Attempt 1 goes unanswered -> advances to Attempt 2 countdown
        phase = AutoRedialStateMachine.onCallDisconnected(
            current = phase,
            number = "+15551234567",
            decision = noAnswerDecision,
            maxAttempts = 2,
            delaySeconds = 2
        )
        assertEquals(AutoRedialPhase.CountingDown("+15551234567", 2, 2, 2, 2), phase)

        // User taps "Call now" on Attempt 2
        phase = AutoRedialStateMachine.callNow(phase)
        assertEquals(AutoRedialPhase.DialingAttempt("+15551234567", 2, 2), phase)

        // Attempt 2 also goes unanswered -> transitions to Completed(attemptsMade = 2)
        phase = AutoRedialStateMachine.onCallDisconnected(
            current = phase,
            number = "+15551234567",
            decision = noAnswerDecision,
            maxAttempts = 2,
            delaySeconds = 2
        )
        assertEquals(AutoRedialPhase.Completed("+15551234567", 2), phase)
    }

    @Test
    fun autoRedialStateMachine_stopsOnActiveOrIncomingOrLocalHangup() {
        val dialing = AutoRedialPhase.DialingAttempt("+15551234567", 1, 3)

        // Answered -> Idle
        assertEquals(AutoRedialPhase.Idle, AutoRedialStateMachine.onCallActive())

        // Incoming call arrives -> Idle immediately
        assertEquals(
            AutoRedialPhase.Idle,
            AutoRedialStateMachine.onCallAdded(dialing, "+15551234567", isIncoming = true)
        )

        // User manually dials a different number -> Idle immediately
        assertEquals(
            AutoRedialPhase.Idle,
            AutoRedialStateMachine.onCallAdded(dialing, "+19998887777", isIncoming = false)
        )

        // User locally cancels attempt -> Idle (does not keep retrying)
        val canceledDecision = AfterCallDecision(
            shouldShowAfterCall = true,
            outcome = AfterCallOutcome.CANCELED,
            canManualAutoRedial = true,
            shouldAutoStartRedial = false
        )
        assertEquals(
            AutoRedialPhase.Idle,
            AutoRedialStateMachine.onCallDisconnected(
                current = dialing,
                number = "+15551234567",
                decision = canceledDecision,
                maxAttempts = 3,
                delaySeconds = 5
            )
        )
    }

    @Test
    fun autoRedialStateMachine_autoStartsOnEligibleDisconnectWhenSettingEnabled() {
        val autoStartDecision = AfterCallDecision(
            shouldShowAfterCall = true,
            outcome = AfterCallOutcome.NO_ANSWER,
            canManualAutoRedial = true,
            shouldAutoStartRedial = true
        )

        val next = AutoRedialStateMachine.onCallDisconnected(
            current = AutoRedialPhase.Idle,
            number = "+15551234567",
            decision = autoStartDecision,
            maxAttempts = 3,
            delaySeconds = 5
        )
        assertEquals(AutoRedialPhase.CountingDown("+15551234567", 1, 3, 5, 5), next)
    }

    @Test
    fun afterCallTimerPolicy_pausesOnInteractionOrActiveRedial() {
        assertTrue(AfterCallTimerPolicy.shouldRunAutoClose(10, userInteracted = false, redialPhase = AutoRedialPhase.Idle))
        assertFalse(AfterCallTimerPolicy.shouldRunAutoClose(0, userInteracted = false, redialPhase = AutoRedialPhase.Idle))
        assertFalse(AfterCallTimerPolicy.shouldRunAutoClose(10, userInteracted = true, redialPhase = AutoRedialPhase.Idle))
        assertFalse(
            AfterCallTimerPolicy.shouldRunAutoClose(
                autoCloseSeconds = 10,
                userInteracted = false,
                redialPhase = AutoRedialPhase.CountingDown("+15551234567", 1, 3, 5, 5)
            )
        )
        assertFalse(
            AfterCallTimerPolicy.shouldRunAutoClose(
                autoCloseSeconds = 10,
                userInteracted = false,
                redialPhase = AutoRedialPhase.DialingAttempt("+15551234567", 1, 3)
            )
        )
        assertTrue(
            AfterCallTimerPolicy.shouldRunAutoClose(
                autoCloseSeconds = 10,
                userInteracted = false,
                redialPhase = AutoRedialPhase.Completed("+15551234567", 3)
            )
        )
    }

    @Test
    fun numbersMatch_handlesFormattingAndCountryPrefixes() {
        assertTrue(AfterCallEngine.numbersMatch("+1 (555) 123-4567", "+15551234567"))
        assertTrue(AfterCallEngine.numbersMatch("+15551234567", "555-123-4567"))
        assertFalse(AfterCallEngine.numbersMatch("+15551234567", "+15559998888"))
        assertTrue(AfterCallEngine.isUssdOrMmi("*124#"))
        assertTrue(AfterCallEngine.isUssdOrMmi("#31#"))
        assertFalse(AfterCallEngine.isUssdOrMmi("+15551234567"))
    }
}
