package br.edu.ctforum.integration.profile

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import java.util.UUID

/** Plan phase-1, slice S1 (criteria 1-3). */
@IntegrationTest
@Import(TestJwtConfig::class)
class MeNicknameTest {
    @Autowired
    lateinit var mvc: MockMvc

    private fun bearer(sub: UUID) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}")}"

    private fun patch(
        sub: UUID,
        json: String,
    ): ResultActionsDsl =
        mvc.patch("/api/v1/me") {
            header("Authorization", bearer(sub))
            contentType = org.springframework.http.MediaType.APPLICATION_JSON
            content = json
        }

    private fun nick(
        sub: UUID,
        nickname: String,
    ) = patch(sub, """{"nickname":"$nickname"}""")

    private fun unique(prefix: String) =
        prefix +
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(10)

    @Test
    fun `criterion 1 - patch returns the new nickname with banned false and GET me agrees`() {
        val sub = UUID.randomUUID()
        val name = unique("Ana_")
        nick(sub, name).andExpect {
            status { isOk() }
            jsonPath("$.id") { value(sub.toString()) }
            jsonPath("$.nickname") { value(name) }
            jsonPath("$.roles[0]") { value("STUDENT") }
            jsonPath("$.banned") { value(false) }
        }
        mvc.get("/api/v1/me") { header("Authorization", bearer(sub)) }.andExpect {
            jsonPath("$.nickname") { value(name) }
            jsonPath("$.banned") { value(false) }
        }
    }

    @Test
    fun `criterion 2 - length boundaries 2 and 31 fail, 3 and 30 pass`() {
        val sub = UUID.randomUUID()
        nick(sub, "ab").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("validation_failed") }
        }
        nick(sub, "a".repeat(31)).andExpect { status { isBadRequest() } }
        nick(sub, unique("x").take(3)).andExpect { status { isOk() } }
        nick(sub, ("b" + UUID.randomUUID().toString().replace("-", "")).take(30)).andExpect { status { isOk() } }
    }

    @Test
    fun `criterion 2 - a space, a missing field and an empty body fail`() {
        val sub = UUID.randomUUID()
        nick(sub, "ana lima").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("validation_failed") }
        }
        patch(sub, "{}").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("validation_failed") }
        }
        patch(sub, """{"nickname":null}""").andExpect { status { isBadRequest() } }
    }

    @Test
    fun `criterion 3 - another user's nickname is taken regardless of case`() {
        val name = unique("ana_")
        nick(UUID.randomUUID(), name).andExpect { status { isOk() } }
        nick(UUID.randomUUID(), name.uppercase()).andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("nickname_taken") }
        }
    }

    @Test
    fun `criterion 3 - the same user may change only the case of their own nickname`() {
        val sub = UUID.randomUUID()
        val name = unique("ana_")
        nick(sub, name).andExpect { status { isOk() } }
        nick(sub, name.uppercase()).andExpect {
            status { isOk() }
            jsonPath("$.nickname") { value(name.uppercase()) }
        }
    }

    @Test
    fun `patch me requires a token`() {
        mvc
            .patch("/api/v1/me") {
                contentType = org.springframework.http.MediaType.APPLICATION_JSON
                content = """{"nickname":"abc"}"""
            }.andExpect { status { isUnauthorized() } }
    }
}
