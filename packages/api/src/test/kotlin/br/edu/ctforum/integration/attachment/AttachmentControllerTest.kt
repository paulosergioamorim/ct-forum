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
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.assertEquals

/** `AttachmentController` and the attachments in the post routes: the HTTP contract. */
@StorageIntegrationTest
@Import(TestJwtConfig::class)
class AttachmentControllerTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var mapper: JsonMapper

    private fun bearer(
        vararg roles: String,
        sub: UUID = UUID.randomUUID(),
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = roles.toList())}"

    private fun send(
        path: String,
        auth: String?,
        body: String = "{}",
    ) = mvc.post(path) {
        auth?.let { header("Authorization", it) }
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private fun json(
        path: String,
        auth: String,
        body: String,
        status: Int,
    ): JsonNode =
        mapper.readTree(
            send(path, auth, body)
                .andExpect { status { isEqualTo(status) } }
                .andReturn()
                .response.contentAsString,
        )

    private fun describe(
        id: String,
        auth: String,
        body: String,
    ) = mvc.patch("/api/v1/attachments/$id") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private fun category(): String {
        val slug =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(20)
        return json("/api/v1/categories", bearer("ADMIN"), """{"name":"at$slug","slug":"at$slug"}""", 201)["id"].asString()
    }

    private val ask = """{"fileName":" foto.png ","contentType":"image/png","size":64}"""

    @Test
    fun `upload, confirm, publish and read go through HTTP`() {
        val auth = bearer("STUDENT")
        val upload = json("/api/v1/attachments", auth, ask, 201)
        val id = upload["id"].asString()
        val headers = upload["uploadHeaders"].properties().associate { it.key to it.value.asString() }
        assertEquals(200, Uploads.put(upload["uploadUrl"].asString(), headers, SampleFiles.png()))
        assertEquals("foto.png", json("/api/v1/attachments/$id/confirm", auth, "{}", 200)["fileName"].asString())
        describe(id, auth, """{"altText":"  Gráfico de limites  "}""").andExpect { status { isNoContent() } }
        val post = json("/api/v1/categories/${category()}/posts", auth, """{"title":"Com foto","attachmentIds":["$id"]}""", 201)
        assertEquals(id, post["attachments"][0]["id"].asString())
        mvc
            .get("/api/v1/posts/${post["id"].asString()}") { header("Authorization", bearer("STUDENT")) }
            .andExpect {
                status { isOk() }
                jsonPath("$.attachments[0].contentType") { value("image/png") }
                jsonPath("$.attachments[0].size") { value(64) }
                jsonPath("$.attachments[0].altText") { value("Gráfico de limites") }
                jsonPath("$.attachments[0].url") { exists() }
                jsonPath("$.attachments[0].urlExpiresAt") { exists() }
            }
    }

    @Test
    fun `a description is refused when too long, someone else's, or once the file is on a post`() {
        val auth = bearer("STUDENT")
        val id = json("/api/v1/attachments", auth, ask, 201)["id"].asString()
        describe(id, auth, """{"altText":"${"a".repeat(301)}"}""").andExpect { status { isBadRequest() } }
        describe(id, bearer("STUDENT"), """{"altText":"x"}""").andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("attachment_not_found") }
        }
        val upload = json("/api/v1/attachments", auth, ask, 201)
        val headers = upload["uploadHeaders"].properties().associate { it.key to it.value.asString() }
        assertEquals(200, Uploads.put(upload["uploadUrl"].asString(), headers, SampleFiles.png()))
        val linked = upload["id"].asString()
        json("/api/v1/attachments/$linked/confirm", auth, "{}", 200)
        json("/api/v1/categories/${category()}/posts", auth, """{"title":"Com foto","attachmentIds":["$linked"]}""", 201)
        describe(linked, auth, """{"altText":"tarde"}""").andExpect {
            status { isUnprocessableContent() }
            jsonPath("$.code") { value("attachment_not_usable") }
        }
    }

    @Test
    fun `an edit of the attachments alone goes through HTTP`() {
        val auth = bearer("STUDENT")
        val upload = json("/api/v1/attachments", auth, ask, 201)
        val id = upload["id"].asString()
        val headers = upload["uploadHeaders"].properties().associate { it.key to it.value.asString() }
        assertEquals(200, Uploads.put(upload["uploadUrl"].asString(), headers, SampleFiles.png()))
        json("/api/v1/attachments/$id/confirm", auth, "{}", 200)
        val post = json("/api/v1/categories/${category()}/posts", auth, """{"title":"Sem foto"}""", 201)["id"].asString()

        fun change(body: String) =
            mvc.patch("/api/v1/posts/$post") {
                header("Authorization", auth)
                contentType = MediaType.APPLICATION_JSON
                content = body
            }
        change("""{"attachmentIds":["$id"]}""").andExpect {
            status { isOk() }
            jsonPath("$.attachments[0].id") { value(id) }
            jsonPath("$.editedAt") { exists() }
        }
        change("""{"title":"Com foto","attachmentIds":null}""").andExpect { jsonPath("$.attachments[0].id") { value(id) } }
        change("""{"attachmentIds":[null]}""").andExpect { status { isBadRequest() } }
        change("""{"attachmentIds":[]}""").andExpect {
            status { isOk() }
            jsonPath("$.attachments") { isEmpty() }
        }
    }

    @Test
    fun `criterion 23 - only moderators and admins list the attachments of a post for moderation`() {
        val post = json("/api/v1/categories/${category()}/posts", bearer("STUDENT"), """{"title":"Sem foto"}""", 201)["id"].asString()

        fun list(
            auth: String?,
            id: String = post,
        ) = mvc.get("/api/v1/moderation/posts/$id/attachments") { auth?.let { header("Authorization", it) } }
        list(null).andExpect { status { isUnauthorized() } }
        list(bearer("STUDENT")).andExpect { status { isForbidden() } }
        listOf("MODERATOR", "ADMIN").forEach { role ->
            list(bearer(role)).andExpect {
                status { isOk() }
                jsonPath("$") { isEmpty() }
            }
        }
        list(bearer("MODERATOR"), UUID.randomUUID().toString()).andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("post_not_found") }
        }
    }

    @Test
    fun `both routes need a token`() {
        send("/api/v1/attachments", null, ask).andExpect { status { isUnauthorized() } }
        send("/api/v1/attachments/${UUID.randomUUID()}/confirm", null).andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `a missing field, an empty size and a null attachment id are validation_failed`() {
        val auth = bearer("STUDENT")
        listOf("""{"contentType":"image/png","size":64}""", """{"fileName":"a.png","contentType":"image/png","size":0}""")
            .forEach { body ->
                send("/api/v1/attachments", auth, body).andExpect {
                    status { isBadRequest() }
                    jsonPath("$.code") { value("validation_failed") }
                }
            }
        send("/api/v1/categories/${category()}/posts", auth, """{"title":"Com foto","attachmentIds":[null]}""")
            .andExpect {
                status { isBadRequest() }
                jsonPath("$.code") { value("validation_failed") }
            }
    }
}
