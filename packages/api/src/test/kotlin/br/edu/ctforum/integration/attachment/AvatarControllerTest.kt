package br.edu.ctforum.integration.attachment

import br.edu.ctforum.support.SampleFiles
import br.edu.ctforum.support.StorageIntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import br.edu.ctforum.support.Uploads
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.assertEquals

/** `AvatarController`: the photo routes and where the photo shows (plan profile criteria 13-19, 26). */
@StorageIntegrationTest
@Import(TestJwtConfig::class)
class AvatarControllerTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var mapper: JsonMapper

    @Autowired
    lateinit var jdbc: JdbcTemplate

    private val sub = UUID.randomUUID()
    private val auth = "Bearer ${TestTokens.token(
        sub = sub.toString(),
        username = "av_${sub.toString().take(8)}",
        roles = listOf("STUDENT"),
    )}"

    private fun request(
        contentType: String = "image/png",
        size: Int = BYTES.size,
        authorization: String = auth,
    ) = mvc.post("/api/v1/me/avatar") {
        header("Authorization", authorization)
        this.contentType = MediaType.APPLICATION_JSON
        content = """{"contentType":"$contentType","size":$size}"""
    }

    @Test
    fun `an avatar is asked, sent, confirmed, shown on me and on the user, and removed`() {
        val upload =
            mapper.readTree(
                request()
                    .andExpect { status { isCreated() } }
                    .andReturn()
                    .response.contentAsString,
            )
        assertEquals(
            200,
            Uploads.put(
                upload["uploadUrl"].asString(),
                upload["uploadHeaders"].propertyNames().associateWith {
                    upload["uploadHeaders"][it].asString()
                },
                BYTES,
            ),
        )
        mvc.post("/api/v1/me/avatar/confirm") { header("Authorization", auth) }.andExpect {
            status { isOk() }
            jsonPath("$.avatarUrl") { isNotEmpty() }
        }
        mvc.get("/api/v1/me") { header("Authorization", auth) }.andExpect { jsonPath("$.avatarUrl") { isNotEmpty() } }
        mvc.get("/api/v1/users/$sub") { header("Authorization", auth) }.andExpect { jsonPath("$.avatarUrl") { isNotEmpty() } }
        mvc.delete("/api/v1/me/avatar") { header("Authorization", auth) }.andExpect { status { isNoContent() } }
        mvc.get("/api/v1/me") { header("Authorization", auth) }.andExpect { jsonPath("$.avatarUrl") { doesNotExist() } }
        mvc.delete("/api/v1/me/avatar") { header("Authorization", auth) }.andExpect { status { isNoContent() } }
    }

    @Test
    fun `a type or a size that is not accepted is 422`() {
        request(contentType = "image/gif").andExpect {
            status { isUnprocessableContent() }
            jsonPath("$.code") { value("attachment_type_not_allowed") }
        }
        request(size = 2 * 1024 * 1024 + 1).andExpect {
            status { isUnprocessableContent() }
            jsonPath("$.code") { value("attachment_too_large") }
        }
    }

    @Test
    fun `criterion 19 - a banned user gets 403 user_banned on the three routes`() {
        val banned = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO user_profile (sub, nickname, created_at, banned_at) VALUES (?, ?, now(), now())",
            banned,
            "ban_" + banned.toString().take(8).replace("-", ""),
        )
        val bannedAuth = "Bearer ${TestTokens.token(sub = banned.toString(), username = "ban", roles = listOf("STUDENT"))}"
        request(authorization = bannedAuth).andExpect { status { isForbidden() } }
        mvc.post("/api/v1/me/avatar/confirm") { header("Authorization", bannedAuth) }.andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("user_banned") }
        }
        mvc.delete("/api/v1/me/avatar") { header("Authorization", bannedAuth) }.andExpect { status { isForbidden() } }
    }

    @Test
    fun `a stranger gets 401`() {
        mvc.post("/api/v1/me/avatar") { contentType = MediaType.APPLICATION_JSON }.andExpect { status { isUnauthorized() } }
    }

    private companion object {
        val BYTES = SampleFiles.png(64)
    }
}
