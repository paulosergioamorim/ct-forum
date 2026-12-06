package br.edu.ctforum.integration.security

import br.edu.ctforum.profile.internal.ProfileServiceImpl
import br.edu.ctforum.support.MovableClock
import br.edu.ctforum.support.RateLimitedIntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.head
import org.springframework.test.web.servlet.put
import java.time.Duration
import java.util.UUID

/** The limits of reads and search with the production values (security-hardening criteria 9-14, AD-066). */
@RateLimitedIntegrationTest
@Import(TestJwtConfig::class)
class RateLimitReadTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var clock: MovableClock

    @Autowired
    lateinit var profiles: ProfileServiceImpl

    private fun user(role: String = "STUDENT"): Pair<UUID, String> {
        val sub = UUID.randomUUID()
        val nickname = "u_${sub.toString().take(8)}"
        profiles.ensureProfile(sub, nickname)
        return sub to "Bearer ${TestTokens.token(sub = sub.toString(), username = nickname, roles = listOf(role))}"
    }

    private fun read(auth: String) = mvc.get("/api/v1/categories") { header("Authorization", auth) }

    private fun search(auth: String) = mvc.get("/api/v1/posts/search?q=ab") { header("Authorization", auth) }

    private fun export(auth: String) = mvc.get("/api/v1/me/export") { header("Authorization", auth) }

    @Test
    fun `criterion 9 - 120 reads pass, the 121st is 429 with Retry-After 1, and one token comes back every 250 ms`() {
        val (_, auth) = user()
        repeat(120) { read(auth).andExpect { status { isOk() } } }
        read(auth).andExpect {
            status { isTooManyRequests() }
            header { string("Retry-After", "1") }
            jsonPath("$.code") { value("rate_limited") }
        }
        clock.advance(Duration.ofMillis(249))
        read(auth).andExpect { status { isTooManyRequests() } }
        clock.advance(Duration.ofMillis(1))
        read(auth).andExpect { status { isOk() } }
        read(auth).andExpect { status { isTooManyRequests() } }
        read(user().second).andExpect { status { isOk() } }
    }

    @Test
    fun `criterion 10 - 30 searches pass, the 31st is 429, one comes back every 500 ms, apart from the reads`() {
        val (_, auth) = user()
        repeat(30) { search(auth).andExpect { status { isOk() } } }
        search(auth).andExpect { status { isTooManyRequests() } }
        read(auth).andExpect { status { isOk() } }
        clock.advance(Duration.ofMillis(499))
        search(auth).andExpect { status { isTooManyRequests() } }
        clock.advance(Duration.ofMillis(1))
        search(auth).andExpect { status { isOk() } }

        val (_, other) = user()
        repeat(120) { read(other).andExpect { status { isOk() } } }
        search(other).andExpect { status { isOk() } }
    }

    @Test
    fun `criterion 11 - the export keeps its own limit and spends no read token`() {
        val (_, auth) = user()
        repeat(3) { export(auth).andExpect { status { isOk() } } }
        export(auth).andExpect { status { isTooManyRequests() } }
        repeat(120) { read(auth).andExpect { status { isOk() } } }
        read(auth).andExpect { status { isTooManyRequests() } }
    }

    @Test
    fun `criterion 12 - a moderator and an admin are never limited on reads or search`() {
        listOf("MODERATOR", "ADMIN").forEach { role ->
            val (_, auth) = user(role)
            repeat(130) { read(auth).andExpect { status { isOk() } } }
            repeat(40) { search(auth).andExpect { status { isOk() } } }
        }
    }

    @Test
    fun `criterion 13 - a write spends no read token and HEAD counts like GET`() {
        val (_, auth) = user()
        repeat(10) {
            mvc.put("/api/v1/posts/${UUID.randomUUID()}/vote") {
                header("Authorization", auth)
                contentType = MediaType.APPLICATION_JSON
                content = """{"value":1}"""
            }
        }
        repeat(120) { read(auth).andExpect { status { isOk() } } }

        val (_, heads) = user()
        repeat(120) { mvc.head("/api/v1/categories") { header("Authorization", heads) }.andExpect { status { isOk() } } }
        read(heads).andExpect { status { isTooManyRequests() } }
    }

    @Test
    fun `criterion 14 - a banned user reads under the same limit, the ban stops writes only`() {
        val (sub, auth) = user()
        profiles.ban(sub)
        repeat(120) { read(auth).andExpect { status { isOk() } } }
        read(auth).andExpect { status { isTooManyRequests() } }
        mvc
            .put("/api/v1/posts/${UUID.randomUUID()}/vote") {
                header("Authorization", auth)
                contentType = MediaType.APPLICATION_JSON
                content = """{"value":1}"""
            }.andExpect {
                status { isForbidden() }
                jsonPath("$.code") { value("user_banned") }
            }
    }
}
