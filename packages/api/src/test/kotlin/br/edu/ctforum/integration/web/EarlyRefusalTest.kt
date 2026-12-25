package br.edu.ctforum.integration.web

import br.edu.ctforum.support.ServerIntegrationTest
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.web.server.LocalServerPort
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What Tomcat or the firewall refuses before a controller sees it is a problem too, with a status of its own. */
@ServerIntegrationTest
class EarlyRefusalTest {
    @LocalServerPort
    var port: Int = 0

    @Autowired
    lateinit var mapper: JsonMapper

    private val http = HttpClient.newHttpClient()

    private fun send(
        method: String,
        path: String,
        contentType: String = "application/json",
    ): HttpResponse<String> {
        val request =
            HttpRequest
                .newBuilder(URI("http://localhost:$port$path"))
                .header("Authorization", "Bearer ${TestTokens.token(roles = listOf("ADMIN"))}")
                .header("Content-Type", contentType)
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build()
        return http.send(request, HttpResponse.BodyHandlers.ofString())
    }

    private fun HttpResponse<String>.assertProblem(
        status: Int,
        code: String,
    ) {
        assertEquals(status, statusCode(), body())
        assertTrue(headers().firstValue("Content-Type").get().startsWith("application/problem+json"))
        assertEquals(code, mapper.readTree(body())["code"].asString())
    }

    @Test
    fun `a method no route has is 405 with a valid token, not 401`() {
        for (method in listOf("TRACE", "QUERY")) {
            val response = send(method, "/health")
            response.assertProblem(405, "method_not_allowed")
            assertTrue(response.headers().firstValue("Allow").isPresent, method)
        }
    }

    @Test
    fun `a url above 8 KB or that the firewall refuses is 400`() {
        send("GET", "/api/v1/posts?cursor=${"a".repeat(9000)}").assertProblem(400, "validation_failed")
        send("GET", "/api/v1/posts/a%3Bb").assertProblem(400, "validation_failed")
    }

    @Test
    fun `a query string that cannot be read is 400, not 500`() {
        send("GET", "/api/v1/posts?=x").assertProblem(400, "validation_failed")
    }

    @Test
    fun `a multipart body without a boundary is 415, not 500`() {
        send("POST", "/api/v1/courses", "multipart/form-data").assertProblem(415, "unsupported_media_type")
    }

    @Test
    fun `the search route offers no method of a post`() {
        val allow = send("OPTIONS", "/api/v1/posts/search").headers().firstValue("Allow").get()
        assertEquals(setOf("GET", "HEAD", "OPTIONS"), allow.split(",").toSet())
    }
}
