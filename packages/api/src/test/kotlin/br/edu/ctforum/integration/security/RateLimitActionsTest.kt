package br.edu.ctforum.integration.security

import br.edu.ctforum.security.core.RateLimitRoutes
import br.edu.ctforum.support.MovableClock
import br.edu.ctforum.support.RateLimitedIntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Import
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import org.springframework.web.servlet.mvc.method.RequestMappingInfo
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping
import tools.jackson.databind.json.JsonMapper
import java.time.Duration
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Plan phase-3 criteria 8-13 over HTTP with the production limits. Unknown targets answer 404, which still spends a
 * token (round 2), so the bursts need no content behind them.
 */
@RateLimitedIntegrationTest
@Import(TestJwtConfig::class)
class RateLimitActionsTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var mapper: JsonMapper

    @Autowired
    lateinit var clock: MovableClock

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    lateinit var mappings: RequestMappingHandlerMapping

    private fun bearer(
        sub: UUID,
        vararg roles: String,
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = roles.toList())}"

    private fun comment(
        auth: String,
        post: Any = UUID.randomUUID(),
    ) = mvc.post("/api/v1/posts/$post/comments") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = """{"body":"texto"}"""
    }

    private fun vote(
        auth: String,
        target: String,
        id: Any = UUID.randomUUID(),
    ) = mvc.put("/api/v1/$target/$id/vote") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = """{"value":1}"""
    }

    private fun report(
        auth: String,
        target: String,
        id: Any = UUID.randomUUID(),
    ) = mvc.post("/api/v1/$target/$id/reports") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = """{"reason":"SPAM"}"""
    }

    private fun ResultActionsDsl.isLimited() =
        andExpect {
            status { isTooManyRequests() }
            jsonPath("$.code") { value("rate_limited") }
        }

    @Test
    fun `criterion 8 - ten comments pass, the eleventh is limited, and one token returns after 30 seconds`() {
        val auth = bearer(UUID.randomUUID(), "STUDENT")
        repeat(10) { comment(auth).andExpect { status { isNotFound() } } }
        comment(auth).isLimited()
        clock.advance(Duration.ofSeconds(30))
        comment(auth).andExpect { status { isNotFound() } }
    }

    @Test
    fun `criterion 9 - votes on posts and comments share one bucket of 60`() {
        val auth = bearer(UUID.randomUUID(), "STUDENT")
        repeat(30) { vote(auth, "posts").andExpect { status { isNotFound() } } }
        repeat(30) { vote(auth, "comments").andExpect { status { isNotFound() } } }
        vote(auth, "posts").isLimited()
        vote(auth, "comments").isLimited()
    }

    @Test
    fun `criterion 10 - reports of posts and comments share one bucket of 5`() {
        val auth = bearer(UUID.randomUUID(), "STUDENT")
        repeat(3) { report(auth, "posts").andExpect { status { isNotFound() } } }
        repeat(2) { report(auth, "comments").andExpect { status { isNotFound() } } }
        report(auth, "posts").isLimited()
        report(auth, "comments").isLimited()
    }

    @Test
    fun `criterion 11 - removing a vote and editing or deleting content never spend a token`() {
        val auth = bearer(UUID.randomUUID(), "STUDENT")
        repeat(100) {
            mvc.delete("/api/v1/posts/${UUID.randomUUID()}/vote") { header("Authorization", auth) }.andExpect { status { isNotFound() } }
            mvc.delete("/api/v1/comments/${UUID.randomUUID()}") { header("Authorization", auth) }.andExpect { status { isNotFound() } }
        }
        repeat(60) { vote(auth, "posts").andExpect { status { isNotFound() } } }
        vote(auth, "posts").isLimited()
    }

    @Test
    fun `criterion 12 - a repeated report and a report of the user's own content are counted like any attempt`() {
        val author = UUID.randomUUID()
        val authorAuth = bearer(author, "STUDENT")
        val admin = bearer(UUID.randomUUID(), "ADMIN")
        val slug =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(20)
        val category =
            mapper
                .readTree(
                    mvc
                        .post("/api/v1/categories") {
                            header("Authorization", admin)
                            contentType = MediaType.APPLICATION_JSON
                            content = """{"name":"rl$slug","slug":"rl$slug"}"""
                        }.andReturn()
                        .response.contentAsString,
                )["id"]
                .asString()
        val post =
            mapper
                .readTree(
                    mvc
                        .post("/api/v1/categories/$category/posts") {
                            header("Authorization", authorAuth)
                            contentType = MediaType.APPLICATION_JSON
                            content = """{"title":"Um título","body":"corpo"}"""
                        }.andReturn()
                        .response.contentAsString,
                )["id"]
                .asString()
        val reporter = bearer(UUID.randomUUID(), "STUDENT")
        report(reporter, "posts", post).andExpect { status { isNoContent() } }
        report(reporter, "posts", post).andExpect { status { isConflict() } }
        report(authorAuth, "posts", post).andExpect { status { isForbidden() } }
        repeat(3) { report(reporter, "posts").andExpect { status { isNotFound() } } }
        report(reporter, "posts", post).isLimited()
    }

    private val freeRoutes =
        setOf(
            "PATCH /api/v1/me",
            "POST /api/v1/me/deletion",
            "DELETE /api/v1/me/deletion",
            "POST /api/v1/admin/account-deletions/{sub}/confirmation",
            "POST /api/v1/attachments/{id}/confirm",
            "PATCH /api/v1/attachments/{id}",
            "POST /api/v1/me/avatar/confirm",
            "DELETE /api/v1/me/avatar",
            "POST /api/v1/categories",
            "PATCH /api/v1/categories/{id}",
            "POST /api/v1/courses",
            "PATCH /api/v1/courses/{id}",
            "PATCH /api/v1/posts/{id}",
            "DELETE /api/v1/posts/{id}",
            "DELETE /api/v1/posts/{id}/vote",
            "PATCH /api/v1/comments/{id}",
            "DELETE /api/v1/comments/{id}",
            "DELETE /api/v1/comments/{id}/vote",
            "PUT /api/v1/moderation/users/{sub}/ban",
            "DELETE /api/v1/moderation/users/{sub}/ban",
            "POST /api/v1/moderation/posts/{id}/removal",
            "POST /api/v1/moderation/comments/{id}/removal",
            "POST /api/v1/moderation/reports/{id}/resolution",
            "POST /api/v1/notifications/{id}/read",
            "POST /api/v1/notifications/read-all",
            "PUT /api/v1/me/email-preferences",
            "PUT /api/v1/me/email-preferences/types/{type}",
        )

    @Test
    fun `criterion 13 - every non-GET route is either counted or on the explicit free list`() {
        val unclassified = mutableListOf<String>()
        val counted = mutableListOf<String>()
        mappings.handlerMethods.keys
            .flatMap { info: RequestMappingInfo ->
                val patterns =
                    info.pathPatternsCondition
                        ?.patternValues
                        .orEmpty()
                        .filter { it.startsWith("/api/v1/") }
                        // `{id:regex}` is the route `{id}`.
                        .map { it.replace(Regex("\\{(\\w+):[^}]+}"), "{$1}") }
                info.methodsCondition.methods
                    .map { HttpMethod.valueOf(it.name) }
                    .filter { it != HttpMethod.GET && it != HttpMethod.HEAD && it != HttpMethod.OPTIONS }
                    .flatMap { m -> patterns.map { "$m $it" } }
            }.distinct()
            .forEach { route ->
                val (method, pattern) = route.split(" ", limit = 2)
                val path = pattern.replace(Regex("\\{[^}]+}"), UUID.randomUUID().toString())
                when {
                    RateLimitRoutes().actionFor(method, path) != null -> counted += route
                    route in freeRoutes -> Unit
                    else -> unclassified += route
                }
            }
        assertTrue(unclassified.isEmpty(), "routes neither counted nor listed as free:\n${unclassified.joinToString("\n")}")
        assertEquals(8, counted.size, "counted routes: $counted")
    }
}
