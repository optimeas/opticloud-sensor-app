package com.optimeas.opticloudsensor.core.connection

/**
 * What the status outside the app shows while transmission is on (see `docs/spec/connection.md`, Status outside the
 * app): the phase, taken from the connection state, and the number of samples waiting in the offline queue.
 */
data class TransmissionStatus(val phase: Phase, val waiting: Long) {
    enum class Phase { SENDING, WAITING, REFUSED }

    /**
     * Decides when a status is shown: a change of the phase at once, a change of the number of waiting samples alone
     * at most every [intervalMillis].
     */
    class Throttle(private val intervalMillis: Long = 15_000) {
        private var shown: TransmissionStatus? = null
        private var shownAt = 0L

        /** Milliseconds to wait before [status] may be shown, 0 for at once, or null if it is shown already. */
        fun delay(status: TransmissionStatus, now: Long): Long? {
            val current = shown ?: return 0
            return when {
                status == current -> null
                status.phase != current.phase -> 0
                else -> (shownAt + intervalMillis - now).coerceAtLeast(0)
            }
        }

        fun shown(status: TransmissionStatus, at: Long) {
            shown = status
            shownAt = at
        }
    }

    companion object {
        fun phase(state: ConnectionState): Phase = when (state) {
            ConnectionState.Connected -> Phase.SENDING
            is ConnectionState.Refused -> Phase.REFUSED
            else -> Phase.WAITING
        }
    }
}
