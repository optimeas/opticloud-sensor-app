package com.optimeas.opticloudsensor.core.connection

import kotlin.test.Test
import kotlin.test.assertEquals

class TransmissionStatusTest {
    @Test
    fun phaseFollowsTheConnectionState() {
        assertEquals(TransmissionStatus.Phase.SENDING, TransmissionStatus.phase(ConnectionState.Connected))
        assertEquals(TransmissionStatus.Phase.WAITING, TransmissionStatus.phase(ConnectionState.Disconnected))
        assertEquals(TransmissionStatus.Phase.WAITING, TransmissionStatus.phase(ConnectionState.Connecting))
        assertEquals(
            TransmissionStatus.Phase.WAITING,
            TransmissionStatus.phase(ConnectionState.Waiting(ConnectionReason.NO_NETWORK, 0, null)),
        )
        assertEquals(
            TransmissionStatus.Phase.REFUSED,
            TransmissionStatus.phase(ConnectionState.Refused(ConnectionReason.TOKEN_REFUSED, 0)),
        )
    }

    @Test
    fun theFirstStatusIsShownAtOnce() {
        val throttle = TransmissionStatus.Throttle()
        assertEquals(0, throttle.delay(TransmissionStatus(TransmissionStatus.Phase.SENDING, 3), now = 1_000))
    }

    @Test
    fun aChangeOfThePhaseIsShownAtOnce() {
        val throttle = TransmissionStatus.Throttle()
        throttle.shown(TransmissionStatus(TransmissionStatus.Phase.SENDING, 3), at = 1_000)
        assertEquals(0, throttle.delay(TransmissionStatus(TransmissionStatus.Phase.WAITING, 3), now = 2_000))
    }

    @Test
    fun aChangeOfTheCountAloneIsShownAtMostEvery15Seconds() {
        val throttle = TransmissionStatus.Throttle()
        throttle.shown(TransmissionStatus(TransmissionStatus.Phase.SENDING, 3), at = 1_000)
        assertEquals(10_000, throttle.delay(TransmissionStatus(TransmissionStatus.Phase.SENDING, 4), now = 6_000))
        assertEquals(0, throttle.delay(TransmissionStatus(TransmissionStatus.Phase.SENDING, 4), now = 16_000))
    }

    @Test
    fun theSameStatusNeedsNoUpdate() {
        val throttle = TransmissionStatus.Throttle()
        throttle.shown(TransmissionStatus(TransmissionStatus.Phase.SENDING, 3), at = 1_000)
        assertEquals(null, throttle.delay(TransmissionStatus(TransmissionStatus.Phase.SENDING, 3), now = 2_000))
    }
}
