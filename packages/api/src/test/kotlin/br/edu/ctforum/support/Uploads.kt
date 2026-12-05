package br.edu.ctforum.support

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

/** What a browser does with the urls of the storage: no credential of its own, only what the url and the headers carry. */
object Uploads {
    private val http: HttpClient = HttpClient.newHttpClient()

    /** The status of a `PUT` of [bytes]; `Content-Length` is written by the client. */
    fun put(
        url: String,
        headers: Map<String, String>,
        bytes: ByteArray,
    ): Int {
        val request = HttpRequest.newBuilder(URI(url)).PUT(HttpRequest.BodyPublishers.ofByteArray(bytes))
        headers.forEach { (name, value) -> request.header(name, value) }
        return http.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode()
    }

    fun get(url: String): HttpResponse<ByteArray> =
        http.send(HttpRequest.newBuilder(URI(url)).GET().build(), HttpResponse.BodyHandlers.ofByteArray())
}

/** The smallest files that read like each type, padded to [size] bytes. */
object SampleFiles {
    fun png(size: Int = 64) = padded(size, byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))

    private fun padded(
        size: Int,
        start: ByteArray,
    ) = start.copyOf(size)
}
