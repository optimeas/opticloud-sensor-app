package com.optimeas.opticloudsensor.core.api

import com.optimeas.opticloudsensor.core.DataVolume.Direction
import com.optimeas.opticloudsensor.core.TrafficCounter
import java.net.URI

/**
 * The size of a REST request or answer as the app sees it (see `docs/spec/connection.md`, Data volume): the start line
 * as in HTTP/1.1, each header line as `Name: value`, the empty line, each line ending with CR LF, and the body.
 */
object HttpMessageSize {
    /** [target] is the path with the query, as in the start line, for example `/api/devices?projectId=1`. */
    fun request(method: String, target: String, headers: Map<String, String>, bodyBytes: Int): Int =
        line("$method $target HTTP/1.1") + headers.entries.sumOf { line("${it.key}: ${it.value}") } + 2 + bodyBytes

    fun response(status: Int, headers: Map<String, List<String>>, bodyBytes: Int): Int =
        line("HTTP/1.1 $status") + headers.entries.sumOf { (name, values) -> values.sumOf { line("$name: $it") } } + 2 + bodyBytes

    private fun line(text: String) = text.encodeToByteArray().size + 2
}

/** Counts every request and answer of [transport] for the data volume. A request that gets no answer counts nothing. */
class CountingTransport(private val transport: HttpTransport, private val counter: TrafficCounter) : HttpTransport {
    override suspend fun send(request: HttpRequest): HttpResponse {
        val response = transport.send(request)
        val uri = URI(request.url)
        val target = (uri.rawPath ?: "/") + (uri.rawQuery?.let { "?$it" } ?: "")
        counter.count(Direction.SENT, HttpMessageSize.request(request.method, target, request.headers, request.body?.size ?: 0))
        counter.count(Direction.RECEIVED, HttpMessageSize.response(response.status, response.headers, response.body.size))
        return response
    }
}
