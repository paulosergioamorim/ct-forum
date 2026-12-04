package br.edu.ctforum.content

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Criteria 1-5 over HTTP: the exact boundaries are in `ContentPolicyEditWindowTest` (fixed clock). */
@IntegrationTest
@Import(TestJwtConfig::class)
class EditWindowTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    private val admin = bearer("ADMIN")
    private val author = UUID.randomUUID()
    private val authorAuth = bearer("STUDENT", sub = author)

    private fun bearer(
        vararg roles: String,
        sub: UUID = UUID.randomUUID(),
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = roles.toList())}"

    private fun json(vararg fields: Pair<String, Any?>) = mapper.writeValueAsString(mapOf(*fields))

    private fun create(
        url: String,
        auth: String,
        body: String,
    ): String {
        val response =
            mvc
                .post(url) {
                    header("Authorization", auth)
                    contentType = MediaType.APPLICATION_JSON
                    content = body
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun newPost(): String {
        val id = UUID.randomUUID().toString().replace("-", "")
        val category = create("/api/v1/categories", admin, json("name" to "ew$id", "slug" to "ew${id.take(20)}"))
        return create("/api/v1/categories/$category/posts", authorAuth, json("title" to "Um título", "body" to "corpo"))
    }

    private fun newComment(): String = create("/api/v1/posts/${newPost()}/comments", authorAuth, json("body" to "texto"))

    private fun age(
        table: String,
        id: String,
        minutes: Long,
        seconds: Long = 0,
    ) {
        jdbc.update(
            "update $table set created_at = now() - make_interval(mins => ?, secs => ?) where id = ?",
            minutes.toInt(),
            seconds.toDouble(),
            UUID.fromString(id),
        )
    }

    private fun editPost(
        id: String,
        auth: String = authorAuth,
    ) = mvc.patch("/api/v1/posts/$id") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = json("title" to "Novo título")
    }

    private fun editComment(
        id: String,
        auth: String = authorAuth,
    ) = mvc.patch("/api/v1/comments/$id") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = json("body" to "novo")
    }

    @Test
    fun `criterion 1 - a post edited inside the window is accepted`() {
        val id = newPost()
        age("post", id, 14, 50)
        editPost(id).andExpect { status { isOk() } }
    }

    @Test
    fun `criterion 2 - a post edited after the window is 422 and unchanged, and an earlier edit does not extend it`() {
        val id = newPost()
        editPost(id).andExpect { status { isOk() } }
        age("post", id, 16)
        editPost(id).andExpect {
            status { isUnprocessableContent() }
            jsonPath("$.code") { value("edit_window_closed") }
        }
        assertEquals("Novo título", jdbc.queryForObject("select title from post where id = ?", String::class.java, UUID.fromString(id)))
        jdbc.update("update post set title = 'Um título' where id = ?", UUID.fromString(id))
        editPost(id).andExpect { status { isUnprocessableContent() } }
        assertEquals("Um título", jdbc.queryForObject("select title from post where id = ?", String::class.java, UUID.fromString(id)))
    }

    @Test
    fun `criterion 3 - comments follow the same window`() {
        val inside = newComment()
        age("comment", inside, 14, 50)
        editComment(inside).andExpect { status { isOk() } }

        val outside = newComment()
        age("comment", outside, 16)
        editComment(outside).andExpect {
            status { isUnprocessableContent() }
            jsonPath("$.code") { value("edit_window_closed") }
        }
        assertEquals("texto", jdbc.queryForObject("select body from comment where id = ?", String::class.java, UUID.fromString(outside)))
        assertNull(
            jdbc.queryForObject("select edited_at from comment where id = ?", java.sql.Timestamp::class.java, UUID.fromString(outside)),
        )
    }

    @Test
    fun `criterion 4 - deleting a two day old post or comment is 204`() {
        val post = newPost()
        age("post", post, 2 * 24 * 60)
        mvc.delete("/api/v1/posts/$post") { header("Authorization", authorAuth) }.andExpect { status { isNoContent() } }

        val comment = newComment()
        age("comment", comment, 2 * 24 * 60)
        mvc.delete("/api/v1/comments/$comment") { header("Authorization", authorAuth) }.andExpect { status { isNoContent() } }
    }

    @Test
    fun `criterion 5 - not_author and content_removed come before the window`() {
        val id = newPost()
        age("post", id, 24 * 60)
        editPost(id, bearer("STUDENT")).andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("not_author") }
        }
        jdbc.update("update post set status = 'REMOVED_BY_MODERATOR' where id = ?", UUID.fromString(id))
        editPost(id).andExpect {
            status { isConflict() }
            jsonPath("$.code") { value("content_removed") }
        }
    }
}
