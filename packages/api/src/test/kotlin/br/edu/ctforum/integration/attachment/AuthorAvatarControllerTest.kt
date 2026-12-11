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
import org.springframework.test.web.servlet.post
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.assertEquals

/** The photo of an author in every response that names one (plan profile S4, criteria 23 and 25). */
@StorageIntegrationTest
@Import(TestJwtConfig::class)
class AuthorAvatarControllerTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var mapper: JsonMapper

    private val withPhoto = UUID.randomUUID()
    private val withoutPhoto = UUID.randomUUID()
    private val reader = UUID.randomUUID()

    private fun bearer(
        sub: UUID,
        role: String = "STUDENT",
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = listOf(role))}"

    private fun send(
        path: String,
        auth: String,
        body: String = "{}",
        status: Int = 201,
    ): JsonNode =
        mapper.readTree(
            mvc
                .post(path) {
                    header("Authorization", auth)
                    contentType = MediaType.APPLICATION_JSON
                    content = body
                }.andExpect { status { isEqualTo(status) } }
                .andReturn()
                .response.contentAsString,
        )

    private fun read(
        path: String,
        sub: UUID,
    ): JsonNode =
        mapper.readTree(
            mvc
                .get(path) { header("Authorization", bearer(sub)) }
                .andExpect { status { isOk() } }
                .andReturn()
                .response.contentAsString,
        )

    private fun givePhoto(sub: UUID) {
        val upload = send("/api/v1/me/avatar", bearer(sub), """{"contentType":"image/png","size":64}""")
        val headers = upload["uploadHeaders"].properties().associate { it.key to it.value.asString() }
        assertEquals(200, Uploads.put(upload["uploadUrl"].asString(), headers, SampleFiles.png()))
        send("/api/v1/me/avatar/confirm", bearer(sub), status = 200)
    }

    @Test
    fun `criterion 23 - post, feed, search, comment and notification carry the photo of who has one and none of who has not`() {
        givePhoto(withPhoto)
        val slug =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(20)
        val category =
            send(
                "/api/v1/categories",
                bearer(UUID.randomUUID(), "ADMIN"),
                """{"name":"av$slug","slug":"av$slug"}""",
            )["id"].asString()
        val word =
            "fotografia" +
                UUID
                    .randomUUID()
                    .toString()
                    .filter { it.isLetter() }
                    .take(10)
        val byPhoto = send("/api/v1/categories/$category/posts", bearer(withPhoto), """{"title":"Com foto $word"}""")["id"].asString()
        val byOther = send("/api/v1/categories/$category/posts", bearer(withoutPhoto), """{"title":"Sem foto $word"}""")["id"].asString()

        val post = read("/api/v1/posts/$byPhoto", reader)
        assertEquals(true, post["author"]["avatarUrl"].asString().startsWith("http"))
        assertEquals(false, read("/api/v1/posts/$byOther", reader)["author"].has("avatarUrl"))

        val feed = read("/api/v1/posts?limit=20&categoryId=$category", reader)["items"]
        assertEquals(setOf(true, false), feed.values().map { it["author"].has("avatarUrl") }.toSet())
        val search = read("/api/v1/posts/search?q=$word&categoryId=$category", reader)["items"]
        assertEquals(1, search.values().map { it["author"].has("avatarUrl") }.count { it })

        send("/api/v1/posts/$byOther/comments", bearer(withPhoto), """{"body":"olá"}""")
        val comments = read("/api/v1/posts/$byOther/comments", reader)["items"]
        assertEquals(true, comments[0]["author"]["avatarUrl"].asString().startsWith("http"))
        val notifications = read("/api/v1/notifications", withoutPhoto)["items"]
        assertEquals(true, notifications[0]["actor"]["avatarUrl"].asString().startsWith("http"))
    }
}
