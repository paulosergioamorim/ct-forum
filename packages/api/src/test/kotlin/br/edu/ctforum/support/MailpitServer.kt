package br.edu.ctforum.support

import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertEquals

/** A real SMTP server that keeps what it receives and shows it over HTTP: the Mailpit of the compose stack. */
object MailpitServer {
    private val container: GenericContainer<*> by lazy {
        GenericContainer("axllent/mailpit:v1.34")
            // An address with a `+` is refused, for a test that needs one the server does not take.
            .withEnv("MP_SMTP_ALLOWED_RECIPIENTS", "^[^+]+@")
            .withExposedPorts(1025, 8025)
            .waitingFor(Wait.forHttp("/api/v1/info").forPort(8025))
            .also { it.start() }
    }

    private val http = HttpClient.newHttpClient()
    private val mapper = JsonMapper.builder().build()

    val smtpHost: String get() = container.host

    val smtpPort: Int get() = container.getMappedPort(1025)

    /** A port nobody listens on, for a server that is down. */
    val closedPort: Int get() = java.net.ServerSocket(0).use { it.localPort }

    /** The messages received for [address], each with its parts. */
    fun messagesTo(address: String): List<JsonNode> {
        val query = URLEncoder.encode("to:$address", Charsets.UTF_8)
        val summaries = get("/api/v1/search?query=$query")["messages"]
        return summaries.toList().map { get("/api/v1/message/${it["ID"].asString()}") }
    }

    private fun get(path: String): JsonNode {
        val request = HttpRequest.newBuilder(URI("http://${container.host}:${container.getMappedPort(8025)}$path")).build()
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        assertEquals(200, response.statusCode(), response.body())
        return mapper.readTree(response.body())
    }
}
