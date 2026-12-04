package br.edu.ctforum.integration.moderation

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
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Plan phase-1, slice S8 (criteria 45-48). */
@IntegrationTest
@Import(TestJwtConfig::class)
class RemovalTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    private val admin = bearer("ADMIN")
    private val moderator = bearer("MODERATOR")
    private val categoryId: String by lazy { createCategory() }

    private fun bearer(
        vararg roles: String,
        sub: UUID = UUID.randomUUID(),
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = roles.toList())}"

    private fun json(vararg fields: Pair<String, Any?>) = mapper.writeValueAsString(mapOf(*fields))

    private fun idOf(result: ResultActionsDsl) = mapper.readTree(result.andReturn().response.contentAsString)["id"].asString()

    private fun createCategory(): String {
        val name = UUID.randomUUID().toString().replace("-", "")
        return idOf(
            mvc
                .post("/api/v1/categories") {
                    header("Authorization", admin)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("name" to "rem$name", "slug" to "rem${name.take(20)}")
                }.andExpect { status { isCreated() } },
        )
    }

    private fun publish(auth: String = bearer("STUDENT")) =
        idOf(
            mvc
                .post("/api/v1/categories/$categoryId/posts") {
                    header("Authorization", auth)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("title" to "Post a moderar", "body" to "texto do post")
                }.andExpect { status { isCreated() } },
        )

    private fun comment(
        postId: String,
        auth: String = bearer("STUDENT"),
        parent: String? = null,
    ) = idOf(
        mvc
            .post("/api/v1/posts/$postId/comments") {
                header("Authorization", auth)
                contentType = MediaType.APPLICATION_JSON
                content = json("body" to "texto do comentário", "parentId" to parent)
            }.andExpect { status { isCreated() } },
    )

    private fun remove(
        kind: String,
        id: Any,
        auth: String = moderator,
        reason: String? = "conteúdo ofensivo",
    ) = mvc.post("/api/v1/moderation/$kind/$id/removal") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = json("reason" to reason)
    }

    private fun ResultActionsDsl.isProblem(
        status: Int,
        code: String,
    ) = andExpect {
        status { isEqualTo(status) }
        content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
        jsonPath("$.code") { value(code) }
    }

    private fun actions(targetId: String) =
        jdbc.queryForList("SELECT action, target_type, reason FROM moderation_action WHERE target_id = ?", UUID.fromString(targetId))

    // --- criterion 45

    @Test
    fun `criterion 45 - a moderator or an admin removes a post, it becomes a placeholder and leaves the feed`() {
        for (who in listOf(moderator, admin)) {
            val id = publish()
            remove("posts", id, who).andExpect { status { isNoContent() } }
            mvc.get("/api/v1/posts/$id") { header("Authorization", bearer("STUDENT")) }.andExpect {
                status { isOk() }
                jsonPath("$.status") { value("REMOVED_BY_MODERATOR") }
                jsonPath("$.title") { value(null) }
                jsonPath("$.body") { value(null) }
                jsonPath("$.author") { value(null) }
            }
            mvc.get("/api/v1/categories/$categoryId/posts?limit=50") { header("Authorization", bearer("STUDENT")) }.andExpect {
                jsonPath("$.items[?(@.id=='$id')]") { isEmpty() }
            }
            val rows = actions(id)
            assertEquals(1, rows.size)
            assertEquals("REMOVE_POST", rows.single()["action"])
            assertEquals("POST", rows.single()["target_type"])
            assertEquals("conteúdo ofensivo", rows.single()["reason"])
        }
    }

    @Test
    fun `criterion 45 - the reason is 3 to 300 characters after trim, and a bad one removes nothing`() {
        val id = publish()
        for (bad in listOf(null, "", "  ab  ", "x".repeat(301))) remove("posts", id, reason = bad).isProblem(400, "validation_failed")
        mvc.get("/api/v1/posts/$id") { header("Authorization", moderator) }.andExpect { jsonPath("$.status") { value("ACTIVE") } }
        assertEquals(0, actions(id).size)

        remove("posts", id, reason = "  abc  ").andExpect { status { isNoContent() } }
        assertEquals("abc", actions(id).single()["reason"])
        val other = publish()
        remove("posts", other, reason = "x".repeat(300)).andExpect { status { isNoContent() } }
    }

    // --- criterion 46

    @Test
    fun `criterion 46 - a removed comment keeps its place, its replies, its votes and its score`() {
        val postId = publish()
        val root = comment(postId)
        val reply = comment(postId, parent = root)
        mvc
            .put("/api/v1/comments/$root/vote") {
                header("Authorization", bearer("STUDENT"))
                contentType = MediaType.APPLICATION_JSON
                content = json("value" to 1)
            }.andExpect { status { isOk() } }

        remove("comments", root, admin).andExpect { status { isNoContent() } }

        mvc.get("/api/v1/posts/$postId/comments") { header("Authorization", bearer("STUDENT")) }.andExpect {
            jsonPath("$.items[0].id") { value(root) }
            jsonPath("$.items[0].status") { value("REMOVED_BY_MODERATOR") }
            jsonPath("$.items[0].body") { value(null) }
            jsonPath("$.items[0].author") { value(null) }
            jsonPath("$.items[0].score") { value(1) }
            jsonPath("$.items[0].replies[0].id") { value(reply) }
            jsonPath("$.items[0].replies[0].status") { value("ACTIVE") }
        }
        assertEquals(
            1,
            jdbc.queryForObject("SELECT count(*) FROM comment_vote WHERE comment_id = ?", Int::class.java, UUID.fromString(root)),
        )
        assertEquals("REMOVE_COMMENT", actions(root).single()["action"])
    }

    // --- criterion 47

    @Test
    fun `criterion 47 - a student gets 403 forbidden, no token 401, and nothing is removed`() {
        val postId = publish()
        val commentId = comment(postId)
        remove("posts", postId, bearer("STUDENT")).isProblem(403, "forbidden")
        remove("comments", commentId, bearer("STUDENT")).isProblem(403, "forbidden")
        mvc
            .post("/api/v1/moderation/posts/$postId/removal") {
                contentType = MediaType.APPLICATION_JSON
                content = json("reason" to "sem token")
            }.andExpect { status { isUnauthorized() } }
        assertEquals(0, actions(postId).size + actions(commentId).size)
    }

    @Test
    fun `criterion 47 - an unknown target is 404 and an item that is already gone is 409, without a second action`() {
        remove("posts", UUID.randomUUID()).isProblem(404, "post_not_found")
        remove("comments", UUID.randomUUID()).isProblem(404, "comment_not_found")

        val author = bearer("STUDENT")
        val removed = publish()
        remove("posts", removed).andExpect { status { isNoContent() } }
        remove("posts", removed).isProblem(409, "content_removed")
        assertEquals(1, actions(removed).size)

        val deleted = publish(author)
        mvc.delete("/api/v1/posts/$deleted") { header("Authorization", author) }.andExpect { status { isNoContent() } }
        remove("posts", deleted).isProblem(409, "content_removed")
        assertEquals(0, actions(deleted).size)

        val commentId = comment(publish(), author)
        mvc.delete("/api/v1/comments/$commentId") { header("Authorization", author) }.andExpect { status { isNoContent() } }
        remove("comments", commentId).isProblem(409, "content_removed")
    }

    @Test
    fun `criterion 47 - two moderators removing the same post at once change it once and record one action`() {
        val id = publish()
        val barrier = CyclicBarrier(2)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val statuses =
                List(2) {
                    pool.submit<Int> {
                        barrier.await(10, TimeUnit.SECONDS)
                        remove("posts", id).andReturn().response.status
                    }
                }.map { it.get(30, TimeUnit.SECONDS) }
            assertEquals(listOf(204, 409), statuses.sorted())
        } finally {
            pool.shutdownNow()
        }
        assertEquals(1, actions(id).size)
    }

    // --- criterion 48

    @Test
    fun `criterion 48 - no response of the API carries the reason of a removal or of a ban`() {
        val author = UUID.randomUUID()
        val authorToken = bearer("STUDENT", sub = author)
        val postId = publish(authorToken)
        val commentId = comment(postId, authorToken)
        val secret = "motivo-secreto-${UUID.randomUUID()}"
        remove("posts", postId, reason = secret).andExpect { status { isNoContent() } }
        remove("comments", commentId, reason = secret).andExpect { status { isNoContent() } }
        mvc
            .put("/api/v1/moderation/users/$author/ban") {
                header("Authorization", moderator)
                contentType = MediaType.APPLICATION_JSON
                content = json("reason" to secret)
            }.andExpect { status { isNoContent() } }

        val paths =
            listOf(
                "/api/v1/posts/$postId",
                "/api/v1/categories/$categoryId/posts?limit=50",
                "/api/v1/posts/$postId/comments",
                "/api/v1/me",
            )
        for (reader in listOf(authorToken, bearer("STUDENT"), moderator, admin)) {
            for (path in paths) {
                val body =
                    mvc
                        .get(path) { header("Authorization", reader) }
                        .andReturn()
                        .response.contentAsString
                assertFalse(secret in body, "$path leaked the reason: $body")
            }
        }
        assertTrue(actions(postId).single()["reason"].toString().contains(secret))
    }
}
