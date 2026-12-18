package com.optimeas.opticloudsensor.core

/**
 * Receives the size of every MQTT packet and every REST request and answer, without the overhead of TLS, TCP, and
 * IP (see `docs/spec/connection.md`, Data volume). The app adds the overhead, the day, and the network.
 */
fun interface TrafficCounter {
    fun count(direction: DataVolume.Direction, bytes: Int)

    companion object {
        val NONE = TrafficCounter { _, _ -> }
    }
}
