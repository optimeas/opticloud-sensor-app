package com.optimeas.opticloudsensor.core

/**
 * Sizes of MQTT 3.1.1 packets in bytes, without the overhead of TLS, TCP, and IP, for the count of the data volume
 * (see `docs/spec/connection.md`, Data volume).
 */
object MqttPacketSize {
    const val CONNACK = 4
    const val PUBACK = 4
    const val PINGREQ = 2
    const val PINGRESP = 2

    fun publish(topic: String, payloadBytes: Int, qos: Int): Int =
        packet(string(topic) + (if (qos > 0) 2 else 0) + payloadBytes)

    /** CONNECT without password and will; [userName] is the access token of the device. */
    fun connect(clientId: String, userName: String?): Int =
        packet(10 + string(clientId) + (userName?.let(::string) ?: 0))

    fun subscribe(topicFilters: List<String>): Int = packet(2 + topicFilters.sumOf { string(it) + 1 })

    fun suback(count: Int): Int = packet(2 + count)

    /** One byte of packet type, one to four bytes of remaining length, and the remaining length. */
    private fun packet(remaining: Int): Int {
        var lengthBytes = 0
        var rest = remaining
        do {
            lengthBytes++
            rest /= 128
        } while (rest > 0)
        return 1 + lengthBytes + remaining
    }

    private fun string(text: String) = 2 + text.encodeToByteArray().size
}