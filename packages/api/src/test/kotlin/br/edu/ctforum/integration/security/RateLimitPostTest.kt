package br.edu.ctforum.integration.security

import br.edu.ctforum.support.MovableClock
import br.edu.ctforum.support.RateLimitedIntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import tools.jackson.databind.json.JsonMapper
import java.time.Duration
import java.util.UUID
import kotlin.test.assertEquals

/** Plan phase-3 criteria 1-6 over HTTP, with the production limits (3 posts, +1 per 5 minutes). */
@RateLimitedIntegrationTest
@Import(TestJwtConfig::class)
class RateLimitPostTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    @Autowired
    lateinit var clock: MovableClock

    private fun bearer(
        sub: UUID,
        vararg roles: String,
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = roles.toList())}"

    private fun category(): String {
        val id = UUID.randomUUID().toString().replace("-", "")
        val response =
            mvc
                .post("/api/v1/categories") {
                    header("Authorization", bearer(UUID.randomUUID(), "ADMIN"))
                    contentType = MediaType.APPLICATION_JSON
                    content = """{"name":"rl$id","slug":"rl${id.take(20)}"}"""
                }.andReturn()
                .response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun createPost(
        category: String,
        auth: String,
        title: String = "Um título",
    ) = mvc.post("/api/v1/categories/$category/posts") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = """{"title":"$title","body":"corpo"}"""
    }

    private fun postCount(category: String) =
        jdbc.queryForObject("SELECT count(*) FROM post WHERE category_id = ?::uuid", Int::class.java, category)

    @Test
    fun `criteria 1 and 4 - three posts pass, the fourth is 429 rate_limited and creates nothing`() {
        val category = category()
        val auth = bearer(UUID.randomUUID(), "STUDENT")
        repeat(3) { createPost(category, auth).andExpect { status { isCreated() } } }
        createPost(category, auth).andExpect {
            status { isTooManyRequests() }
            header { exists("Retry-After") }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("rate_limited") }
            jsonPath("$.status") { value(429) }
        }
        assertEquals(3, postCount(category))
        createPost(category, bearer(UUID.randomUUID(), "STUDENT")).andExpect { status { isCreated() } }
    }

    @Test
    fun `criteria 2 and 3 - Retry-After counts the seconds left and the user posts again after the refill`() {
        val category = category()
        val auth = bearer(UUID.randomUUID(), "STUDENT")
        repeat(3) { createPost(category, auth) }
        clock.advance(Duration.ofSeconds(30))
        createPost(category, auth).andExpect {
            status { isTooManyRequests() }
            header { string("Retry-After", "270") }
        }
        clock.advance(Duration.ofSeconds(270))
        createPost(category, auth).andExpect { status { isCreated() } }
    }

    @Test
    fun `criterion 6 - an attempt the controller rejects spends a token too`() {
        val category = category()
        val auth = bearer(UUID.randomUUID(), "STUDENT")
        repeat(3) { createPost(category, auth, title = "").andExpect { status { isBadRequest() } } }
        createPost(category, auth).andExpect {
            status { isTooManyRequests() }
            jsonPath("$.code") { value("rate_limited") }
        }
    }
}
