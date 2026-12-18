package com.optimeas.opticloudsensor.core.api

import com.optimeas.opticloudsensor.core.DataVolume.Direction
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest

class CountingTransportTest {
    @Test
    fun requestCountsStartLineHeaderLinesBlankLineAndBody() {
        // "POST /api/auth/login HTTP/1.1\r\n" = 31, "Accept: application/json\r\n" = 26, "\r\n" = 2, body 5.
        assertEquals(64, HttpMessageSize.request("POST", "/api/auth/login", mapOf("Accept" to "application/json"), 5))
    }

    @Test
    fun responseCountsEveryValueOfAHeaderAsALine() {
        // "HTTP/1.1 200\r\n" = 14, "Set-Cookie: a\r\n" = 15 twice, "\r\n" = 2, body 10.
        assertEquals(56, HttpMessageSize.response(200, mapOf("Set-Cookie" to listOf("a", "a")), 10))
    }

    @Test
    fun transportCountsRequestAndAnswerWithPathAndQuery() = runTest {
        val counted = mutableListOf<Pair<Direction, Int>>()
        val inner = HttpTransport { HttpResponse(200, "{}".toByteArray(), mapOf("Content-Type" to listOf("application/json"))) }
        val transport = CountingTransport(inner) { direction, bytes -> counted += direction to bytes }
        transport.send(HttpRequest("GET", "https://example.com/api/devices?projectId=1&limit=50", mapOf("Accept" to "application/json")))
        assertEquals(
            listOf(
                Direction.SENT to HttpMessageSize.request("GET", "/api/devices?projectId=1&limit=50", mapOf("Accept" to "application/json"), 0),
                Direction.RECEIVED to HttpMessageSize.response(200, mapOf("Content-Type" to listOf("application/json")), 2),
            ),
            counted,
        )
    }

    @Test
    fun aRequestThatFailsCountsNothing() = runTest {
        val counted = mutableListOf<Pair<Direction, Int>>()
        val transport = CountingTransport({ throw IOException("unreachable") }) { direction, bytes -> counted += direction to bytes }
        assertFailsWith<IOException> { transport.send(HttpRequest("GET", "https://example.com/api/x", emptyMap())) }
        assertEquals(emptyList(), counted)
    }
}
