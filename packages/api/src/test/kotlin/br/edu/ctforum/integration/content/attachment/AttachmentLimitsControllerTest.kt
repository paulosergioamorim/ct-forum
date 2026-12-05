package br.edu.ctforum.integration.content.attachment

import br.edu.ctforum.support.StorageIntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.post
import tools.jackson.databind.json.JsonMapper
import java.util.UUID

/** The limits of an upload request over HTTP (plan attachments S2, criteria 11, 12, 13 and 18). */
@StorageIntegrationTest
@Import(TestJwtConfig::class)
class AttachmentLimitsControllerTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var mapper: JsonMapper

    private fun bearer(
        role: String = "STUDENT",
        sub: UUID = UUID.randomUUID(),
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = listOf(role))}"

    private fun ask(
        fileName: String = "foto.png",
        contentType: String = "image/png",
        size: Long = 64,
        auth: String = bearer(),
    ) = mvc.post("/api/v1/attachments") {
        header("Authorization", auth)
        this.contentType = MediaType.APPLICATION_JSON
        content = mapper.writeValueAsString(mapOf("fileName" to fileName, "contentType" to contentType, "size" to size))
    }

    @Test
    fun `criteria 11 and 12 - the refusals carry their codes, and the largest sizes pass`() {
        listOf("image/png" to 10485760L, "video/mp4" to 104857600L).forEach { (type, max) ->
            ask(contentType = type, size = max).andExpect { status { isCreated() } }
            ask(contentType = type, size = max + 1).andExpect {
                status { isUnprocessableContent() }
                jsonPath("$.code") { value("attachment_too_large") }
            }
        }
        ask(contentType = "image/svg+xml").andExpect {
            status { isUnprocessableContent() }
            jsonPath("$.code") { value("attachment_type_not_allowed") }
        }
        ask(size = 0).andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("validation_failed") }
        }
    }

    @Test
    fun `criterion 13 - an empty, long, pathed or control character file name is validation_failed`() {
        listOf("", "   ", "a".repeat(256), "a/b.png", "a\\b.png", "a\u0000b.png", "a\nb.png", "a\u007Fb.png", "a\u0085b.png")
            .forEach { name ->
                ask(fileName = name).andExpect {
                    status { isBadRequest() }
                    jsonPath("$.code") { value("validation_failed") }
                    jsonPath("$.errors[0].field") { value("fileName") }
                }
            }
        listOf("a".repeat(255), "  ${"a".repeat(255)}  ", "relatório (final) \"v2\"..pdf")
            .forEach { name -> ask(fileName = name).andExpect { status { isCreated() } } }
    }

    @Test
    fun `criterion 18 - the role of the token decides who has a quota`() {
        listOf("STUDENT" to 422, "MODERATOR" to 201, "ADMIN" to 201).forEach { (role, last) ->
            val auth = bearer(role)
            repeat(5) { ask(contentType = "video/mp4", size = 104857600, auth = auth).andExpect { status { isCreated() } } }
            ask(auth = auth).andExpect {
                status { isEqualTo(last) }
                if (last == 422) jsonPath("$.code") { value("attachment_quota_exceeded") }
            }
        }
    }
}
