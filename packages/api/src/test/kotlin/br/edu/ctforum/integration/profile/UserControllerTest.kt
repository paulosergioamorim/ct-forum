package br.edu.ctforum.integration.profile

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.util.UUID

/** `UserController`: what a signed-in user reads of another user (plan profile criteria 8 and 9). */
@IntegrationTest
@Import(TestJwtConfig::class)
class UserControllerTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    private val reader = "Bearer ${TestTokens.token(sub = UUID.randomUUID().toString(), username = "reader_u", roles = listOf("STUDENT"))}"

    private fun profile(
        sub: UUID,
        bannedAt: String? = null,
        about: String? = null,
    ) = jdbc.update(
        "INSERT INTO user_profile (sub, nickname, created_at, banned_at, about, bio) VALUES (?, ?, now(), ${bannedAt ?: "NULL"}, ?, ?)",
        sub,
        "u_" + sub.toString().take(12).replace("-", ""),
        about,
        "# bio",
    )

    @Test
    fun `criterion 8 - a user is read with its text and no mark of a ban, banned or not`() {
        val free = UUID.randomUUID()
        val banned = UUID.randomUUID()
        profile(free, about = "sobre")
        profile(banned, bannedAt = "now()")
        mvc.get("/api/v1/users/$free") { header("Authorization", reader) }.andExpect {
            status { isOk() }
            jsonPath("$.id") { value(free.toString()) }
            jsonPath("$.about") { value("sobre") }
            jsonPath("$.bio") { value("# bio") }
            jsonPath("$.createdAt") { isNotEmpty() }
            jsonPath("$.banned") { doesNotExist() }
        }
        mvc.get("/api/v1/users/$banned") { header("Authorization", reader) }.andExpect {
            status { isOk() }
            jsonPath("$.banned") { doesNotExist() }
        }
    }

    @Test
    fun `criterion 9 - an unknown id and the pseudonym of a deleted account are 404 user_not_found`() {
        val pseudonym = UUID.randomUUID()
        jdbc.update("INSERT INTO user_profile (sub, nickname, created_at, deleted) VALUES (?, 'usuário removido', now(), true)", pseudonym)
        listOf(UUID.randomUUID(), pseudonym).forEach {
            mvc.get("/api/v1/users/$it") { header("Authorization", reader) }.andExpect {
                status { isNotFound() }
                content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
                jsonPath("$.code") { value("user_not_found") }
            }
        }
    }

    @Test
    fun `a stranger gets 401`() {
        mvc.get("/api/v1/users/${UUID.randomUUID()}").andExpect { status { isUnauthorized() } }
    }
}
