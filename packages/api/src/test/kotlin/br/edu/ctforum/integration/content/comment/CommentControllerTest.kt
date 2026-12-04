package br.edu.ctforum.integration.content.comment

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.delete
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** `CommentController`: HTTP contract of comments. */
@IntegrationTest
@Import(TestJwtConfig::class)
class CommentControllerTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    private val admin = bearer("ADMIN")
    private val categoryId: String by lazy { createCategory() }

    private fun bearer(
        vararg roles: String,
        sub: UUID = UUID.randomUUID(),
        username: String = "u_${sub.toString().take(8)}",
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = username, roles = roles.toList())}"

    private fun json(vararg fields: Pair<String, Any?>) = mapper.writeValueAsString(mapOf(*fields))

    private fun createCategory(): String {
        val id = UUID.randomUUID().toString().replace("-", "")
        val response =
            mvc
                .post("/api/v1/categories") {
                    header("Authorization", admin)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("name" to "cmt$id", "slug" to "cmt${id.take(20)}")
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    /** A fresh post, so each test owns its tree. */
    private fun newPost(): String {
        val response =
            mvc
                .post("/api/v1/categories/$categoryId/posts") {
                    header("Authorization", bearer("STUDENT"))
                    contentType = MediaType.APPLICATION_JSON
                    content = json("title" to "Post de teste", "body" to "corpo")
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun comment(
        postId: Any,
        auth: String,
        body: String,
    ) = mvc.post("/api/v1/posts/$postId/comments") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    /** Creates a comment and returns its id. */
    private fun add(
        postId: String,
        text: String,
        parentId: String? = null,
        auth: String = bearer("STUDENT"),
    ): String {
        val response =
            comment(postId, auth, json("body" to text, "parentId" to parentId))
                .andExpect { status { isCreated() } }
                .andReturn()
                .response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    /** A chain of [levels] comments, each replying to the previous; returns the ids from level 1 down. */
    private fun chain(
        postId: String,
        levels: Int,
    ): List<String> {
        val ids = mutableListOf<String>()
        repeat(levels) { ids += add(postId, "nível ${it + 1}", ids.lastOrNull()) }
        return ids
    }

    private fun list(
        postId: Any,
        query: String = "",
        auth: String = bearer("STUDENT"),
    ) = mvc.get("/api/v1/posts/$postId/comments$query") { header("Authorization", auth) }

    private fun page(
        postId: Any,
        query: String = "",
    ): JsonNode =
        mapper.readTree(
            list(postId, query)
                .andExpect { status { isOk() } }
                .andReturn()
                .response.contentAsString,
        )

    private fun edit(
        id: Any,
        auth: String,
        body: String,
    ) = mvc.patch("/api/v1/comments/$id") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private fun remove(
        id: Any,
        auth: String,
    ) = mvc.delete("/api/v1/comments/$id") { header("Authorization", auth) }

    private fun setStatus(
        id: String,
        status: String,
    ) = jdbc.update("UPDATE comment SET status = ? WHERE id = ?", status, UUID.fromString(id))

    private fun JsonNode.ids(): List<String> = (0 until size()).map { get(it)["id"].asString() }

    private fun ResultActionsDsl.isValidationFailed() =
        andExpect {
            status { isBadRequest() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("validation_failed") }
        }

    private fun ResultActionsDsl.isProblem(
        status: Int,
        code: String,
    ) = andExpect {
        status { isEqualTo(status) }
        jsonPath("$.code") { value(code) }
    }

    @Test
    fun `criterion 24 - a user who never called me comments on a post and gets the full Comment shape at depth 1`() {
        val postId = newPost()
        val sub = UUID.randomUUID()
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM user_profile WHERE sub = ?", Int::class.java, sub))
        val response =
            comment(postId, bearer("STUDENT", sub = sub, username = "Bia.Souza"), json("body" to "Primeiro!"))
                .andExpect {
                    status { isCreated() }
                    jsonPath("$.postId") { value(postId) }
                    jsonPath("$.parentId") { value(null) }
                    jsonPath("$.depth") { value(1) }
                    jsonPath("$.body") { value("Primeiro!") }
                    jsonPath("$.score") { value(0) }
                    jsonPath("$.myVote") { value(0) }
                    jsonPath("$.status") { value("ACTIVE") }
                    jsonPath("$.editedAt") { value(null) }
                    jsonPath("$.author.id") { value(sub.toString()) }
                    jsonPath("$.author.nickname") { value("bia_souza") }
                    jsonPath("$.createdAt") { exists() }
                    jsonPath("$.replies") { doesNotExist() }
                }.andReturn()
                .response.contentAsString
        val id = UUID.fromString(mapper.readTree(response)["id"].asString())
        assertEquals(7, id.version())
        assertEquals(id, jdbc.queryForObject("SELECT root_id FROM comment WHERE id = ?", UUID::class.java, id))
        assertEquals(sub, jdbc.queryForObject("SELECT author_sub FROM comment WHERE id = ?", UUID::class.java, id))
    }

    @Test
    fun `criterion 24 - no token is 401 and a banned user gets user_banned before validation`() {
        val postId = newPost()
        mvc
            .post("/api/v1/posts/$postId/comments") {
                contentType = MediaType.APPLICATION_JSON
                content = json("body" to "sem token")
            }.andExpect { status { isUnauthorized() } }
        val sub = UUID.randomUUID()
        val auth = bearer("STUDENT", sub = sub)
        add(postId, "antes do ban", auth = auth)
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", sub)
        comment(postId, auth, "{}").isProblem(403, "user_banned")
    }

    @Test
    fun `criterion 25 - body is 1 to 5000 characters after trim`() {
        val postId = newPost()
        val auth = bearer("STUDENT")
        comment(postId, auth, json("body" to "")).isValidationFailed()
        comment(postId, auth, json("body" to "   ")).isValidationFailed()
        comment(postId, auth, json("body" to null)).isValidationFailed()
        comment(postId, auth, "{}").isValidationFailed()
        comment(postId, auth, json("body" to "x")).andExpect { status { isCreated() } }
        comment(postId, auth, json("body" to "c".repeat(5000))).andExpect { status { isCreated() } }
        comment(postId, auth, json("body" to "c".repeat(5001))).isValidationFailed()
        // the indentation of the first line is kept, so it counts (plan markdown, criterion 6)
        comment(postId, auth, json("body" to "  ${"c".repeat(5000)}")).isValidationFailed()
        comment(postId, auth, json("body" to "\n \n${"c".repeat(5000)}  "))
            .andExpect {
                status { isCreated() }
                jsonPath("$.body") { value("c".repeat(5000)) }
            }
        comment(postId, auth, json("body" to "x", "parentId" to "not-a-uuid")).isValidationFailed()
    }

    @Test
    fun `criterion 28 - a post without comments gives an empty page, an unknown post is 404`() {
        val postId = newPost()
        list(postId).andExpect {
            status { isOk() }
            jsonPath("$.items.length()") { value(0) }
            jsonPath("$.nextCursor") { value(null) }
        }
        list(UUID.randomUUID()).isProblem(404, "post_not_found")
        mvc.get("/api/v1/posts/$postId/comments").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `criterion 28 - limit must be between 1 and 50`() {
        val postId = newPost()
        list(postId, "?limit=0").isValidationFailed()
        list(postId, "?limit=-1").isValidationFailed()
        list(postId, "?limit=51").isValidationFailed()
        list(postId, "?limit=abc").isValidationFailed()
        list(postId, "?limit=1").andExpect { status { isOk() } }
        list(postId, "?limit=50").andExpect { status { isOk() } }
    }

    @Test
    fun `criterion 30 - the author edits the body and editedAt is filled`() {
        val postId = newPost()
        val sub = UUID.randomUUID()
        val auth = bearer("STUDENT", sub = sub)
        val id = add(postId, "original", auth = auth)
        edit(id, auth, json("body" to "\n  corrigido  ")).andExpect {
            status { isOk() }
            jsonPath("$.body") { value("  corrigido") }
            jsonPath("$.editedAt") { isNotEmpty() }
            jsonPath("$.status") { value("ACTIVE") }
            jsonPath("$.replies") { doesNotExist() }
        }
        assertEquals("  corrigido", page(postId)["items"][0]["body"].asString())
        assertNotNull(page(postId)["items"][0]["editedAt"].asString())
    }

    @Test
    fun `criterion 30 - an edit body follows the same 1 to 5000 rule`() {
        val postId = newPost()
        val auth = bearer("STUDENT")
        val id = add(postId, "original", auth = auth)
        edit(id, auth, json("body" to "   ")).isValidationFailed()
        edit(id, auth, "{}").isValidationFailed()
        edit(id, auth, json("body" to "e".repeat(5001))).isValidationFailed()
        edit(id, auth, json("body" to "e".repeat(5000))).andExpect { status { isOk() } }
    }

    @Test
    fun `criterion 30 - someone else, a moderator and an admin get 403 not_author on edit and delete`() {
        val postId = newPost()
        val id = add(postId, "meu")
        for (auth in listOf(bearer("STUDENT"), bearer("MODERATOR"), bearer("ADMIN"))) {
            edit(id, auth, json("body" to "invadido")).isProblem(403, "not_author")
            remove(id, auth).isProblem(403, "not_author")
        }
        assertEquals("ACTIVE", jdbc.queryForObject("SELECT status FROM comment WHERE id = ?", String::class.java, UUID.fromString(id)))
        assertEquals("meu", jdbc.queryForObject("SELECT body FROM comment WHERE id = ?", String::class.java, UUID.fromString(id)))
    }

    @Test
    fun `criterion 30 - the author deletes with 204 and the comment becomes DELETED_BY_AUTHOR but stays in the tree`() {
        val postId = newPost()
        val auth = bearer("STUDENT")
        val id = add(postId, "apagar", auth = auth)
        add(postId, "resposta", id)
        remove(id, auth).andExpect { status { isNoContent() } }
        assertEquals(
            "DELETED_BY_AUTHOR",
            jdbc.queryForObject("SELECT status FROM comment WHERE id = ?", String::class.java, UUID.fromString(id)),
        )
        val item = page(postId)["items"][0]
        assertEquals("DELETED_BY_AUTHOR", item["status"].asString())
        assertEquals(1, item["replies"].size())
    }

    @Test
    fun `criterion 30 - an unknown id is 404 comment_not_found and a banned author gets user_banned`() {
        val auth = bearer("STUDENT")
        edit(UUID.randomUUID(), auth, json("body" to "x")).isProblem(404, "comment_not_found")
        remove(UUID.randomUUID(), auth).isProblem(404, "comment_not_found")

        val postId = newPost()
        val sub = UUID.randomUUID()
        val banned = bearer("STUDENT", sub = sub)
        val id = add(postId, "meu", auth = banned)
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", sub)
        edit(id, banned, json("body" to "x")).isProblem(403, "user_banned")
        remove(id, banned).isProblem(403, "user_banned")
    }

    @Test
    fun `a body the markdown rules refuse is a 400 problem over HTTP`() {
        comment(newPost(), bearer("STUDENT"), json("body" to "<b>a</b>")).andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("html_not_allowed") }
        }
    }

    @Test
    fun `the list forwards the cursor and carries the vote of whoever calls`() {
        val postId = newPost()
        val first = add(postId, "primeiro")
        val second = add(postId, "segundo")
        val me = bearer("STUDENT")
        mvc
            .put("/api/v1/comments/$first/vote") {
                header("Authorization", me)
                contentType = MediaType.APPLICATION_JSON
                content = json("value" to 1)
            }.andExpect { status { isOk() } }

        val head = mapper.readTree(list(postId, "?limit=1", me).andReturn().response.contentAsString)
        assertEquals(listOf(first), head["items"].ids())
        assertEquals(1, head["items"][0]["myVote"].asInt())
        assertEquals(listOf(second), page(postId, "?limit=1&cursor=${head["nextCursor"].asString()}")["items"].ids())
        assertEquals(0, page(postId)["items"][0]["myVote"].asInt())
    }
}
