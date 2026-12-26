package br.edu.ctforum.integration.security

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import gateprobe.GateProbeController
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Import
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request
import org.springframework.web.servlet.mvc.method.RequestMappingInfo
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping
import java.util.UUID
import kotlin.test.assertTrue

/**
 * Plan phase-1 criterion 43 (AD-010): every non-GET mapping under the `/api/v1` prefix, called by a banned user who holds
 * only STUDENT, answers 403 `user_banned`. A STUDENT would get `forbidden` from the role check on the admin and
 * moderation routes, so this also proves the ban check runs first. The routes are discovered, so a future write route
 * is covered without anyone adding it here. The one exception is asking for and cancelling the deletion of the own
 * account, which a banned user may do (plan lgpd criterion 11).
 */
@IntegrationTest
@Import(TestJwtConfig::class, GateProbeController::class)
class WriteGateCoverageTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    lateinit var mappings: RequestMappingHandlerMapping

    private data class Route(
        val method: HttpMethod,
        val pattern: String,
    )

    private val openToBanned =
        setOf(Route(HttpMethod.POST, "/api/v1/me/deletion"), Route(HttpMethod.DELETE, "/api/v1/me/deletion"))

    private fun writeRoutes(): List<Route> =
        mappings.handlerMethods.keys
            .flatMap { info: RequestMappingInfo ->
                val patterns =
                    info.pathPatternsCondition
                        ?.patternValues
                        .orEmpty()
                        .filter { it.startsWith("/api/v1/") }
                val methods = info.methodsCondition.methods.map { HttpMethod.valueOf(it.name) }
                methods.filter { it != HttpMethod.GET && it != HttpMethod.HEAD && it != HttpMethod.OPTIONS }.flatMap { m ->
                    patterns.map { Route(m, it) }
                }
            }.distinct()
            .sortedBy { "${it.pattern} ${it.method}" }

    @Test
    fun `criterion 43 - the enumeration finds the known write routes, so it is not vacuous`() {
        val found = writeRoutes().map { "${it.method} ${it.pattern}" }
        assertTrue("PATCH /api/v1/me" in found, "found: $found")
        assertTrue("PUT /api/v1/moderation/users/{sub}/ban" in found, "found: $found")
        assertTrue("DELETE /api/v1/moderation/users/{sub}/ban" in found, "found: $found")
    }

    @Test
    fun `criterion 43 - a banned STUDENT gets 403 user_banned on every non-GET route, admin and moderation ones included`() {
        val routes = writeRoutes()
        assertTrue(routes.containsAll(openToBanned), "the exceptions must be existing routes: $routes")
        val sub = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO user_profile (sub, nickname, created_at, banned_at) VALUES (?, ?, now(), now())",
            sub,
            "banned_${sub.toString().take(8)}",
        )
        val token = TestTokens.token(sub = sub.toString(), username = "banned_user", roles = listOf("STUDENT"))

        val failures = mutableListOf<String>()
        for (route in routes - openToBanned) {
            val path = route.pattern.replace(Regex("\\{[^}]+}"), UUID.randomUUID().toString())
            val response =
                mvc
                    .request(route.method, path) {
                        header("Authorization", "Bearer $token")
                        contentType = MediaType.APPLICATION_JSON
                        content = "{}"
                    }.andReturn()
                    .response
            if (response.status != 403 || !response.contentAsString.contains("\"user_banned\"")) {
                failures += "${route.method} ${route.pattern} -> ${response.status} ${response.contentAsString}"
            }
        }
        assertTrue(failures.isEmpty(), "routes that let a banned user through:\n${failures.joinToString("\n")}")
    }
}
