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
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.util.Base64
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Criteria 24-30 (S5). */
@IntegrationTest
@Import(TestJwtConfig::class)
class CommentTest {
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

    // --- criterion 24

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
    fun `criterion 24 - a reply has the depth of its parent plus one and keeps the root of the tree`() {
        val postId = newPost()
        val ids = chain(postId, 3)
        for ((index, id) in ids.withIndex()) {
            val row = jdbc.queryForMap("SELECT depth, parent_id, root_id FROM comment WHERE id = ?", UUID.fromString(id))
            assertEquals(index + 1, (row["depth"] as Number).toInt())
            assertEquals(if (index == 0) null else UUID.fromString(ids[index - 1]), row["parent_id"])
            assertEquals(UUID.fromString(ids[0]), row["root_id"])
        }
        val reply =
            mapper.readTree(
                comment(postId, bearer("STUDENT"), json("body" to "r", "parentId" to ids[1])).andReturn().response.contentAsString,
            )
        assertEquals(3, reply["depth"].asInt())
        assertEquals(ids[1], reply["parentId"].asString())
    }

    @Test
    fun `criterion 24 - ids of comments follow creation order, which the cursor relies on`() {
        val postId = newPost()
        val ids = List(5) { UUID.fromString(add(postId, "c$it")) }
        assertEquals(ids.sorted(), ids)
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

    // --- criterion 25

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

    // --- criterion 26

    @Test
    fun `criterion 26 - a parent that does not exist is 404 comment_not_found`() {
        val postId = newPost()
        comment(postId, bearer("STUDENT"), json("body" to "órfão", "parentId" to UUID.randomUUID().toString()))
            .isProblem(404, "comment_not_found")
    }

    @Test
    fun `criterion 26 - a parent of another post is 404 comment_not_found and nothing is stored`() {
        val postA = newPost()
        val postB = newPost()
        val inA = add(postA, "em A")
        comment(postB, bearer("STUDENT"), json("body" to "cruzado", "parentId" to inA)).isProblem(404, "comment_not_found")
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM comment WHERE post_id = ?", Int::class.java, UUID.fromString(postB)))
    }

    @Test
    fun `criterion 26 - a parent at level 5 gives depth 6, a parent at level 6 gives 422 max_depth_exceeded`() {
        val postId = newPost()
        val ids = chain(postId, 5)
        val sixth =
            comment(postId, bearer("STUDENT"), json("body" to "nível 6", "parentId" to ids[4]))
                .andExpect {
                    status { isCreated() }
                    jsonPath("$.depth") { value(6) }
                }.andReturn()
                .response.contentAsString
        val level6 = mapper.readTree(sixth)["id"].asString()
        comment(postId, bearer("STUDENT"), json("body" to "nível 7", "parentId" to level6)).andExpect {
            status { isUnprocessableContent() }
            jsonPath("$.code") { value("max_depth_exceeded") }
        }
        assertEquals(6, jdbc.queryForObject("SELECT count(*) FROM comment WHERE post_id = ?", Int::class.java, UUID.fromString(postId)))
    }

    // --- criterion 27

    @Test
    fun `criterion 27 - an unknown post is 404 post_not_found`() {
        comment(UUID.randomUUID(), bearer("STUDENT"), json("body" to "no vazio")).isProblem(404, "post_not_found")
    }

    @Test
    fun `criterion 27 - a deleted or removed post is 409 content_removed`() {
        for (status in listOf("DELETED_BY_AUTHOR", "REMOVED_BY_MODERATOR")) {
            val postId = newPost()
            jdbc.update("UPDATE post SET status = ? WHERE id = ?", status, UUID.fromString(postId))
            comment(postId, bearer("STUDENT"), json("body" to "tarde demais")).isProblem(409, "content_removed")
        }
    }

    @Test
    fun `criterion 27 - a deleted or removed parent is 409 content_removed, an active one is fine`() {
        val postId = newPost()
        val parent = add(postId, "pai")
        comment(postId, bearer("STUDENT"), json("body" to "filho", "parentId" to parent)).andExpect { status { isCreated() } }
        for (status in listOf("DELETED_BY_AUTHOR", "REMOVED_BY_MODERATOR")) {
            setStatus(parent, status)
            comment(postId, bearer("STUDENT"), json("body" to "filho", "parentId" to parent)).isProblem(409, "content_removed")
        }
    }

    // --- criterion 28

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
    fun `criterion 28 - roots come oldest first, each with its whole subtree oldest first, with author nicknames`() {
        val postId = newPost()
        val ana = bearer("STUDENT", username = "ana")
        val beto = bearer("STUDENT", username = "beto")
        val r1 = add(postId, "raiz 1", auth = ana)
        val r2 = add(postId, "raiz 2", auth = beto)
        val a = add(postId, "r1 filho a", r1, beto)
        val b = add(postId, "r1 filho b", r1, ana)
        val a1 = add(postId, "a neto", a, ana)
        val r2a = add(postId, "r2 filho", r2, ana)
        val a1x = add(postId, "a bisneto", a1, beto)
        val late = add(postId, "r1 filho c", r1, beto)

        val items = page(postId)["items"]
        assertEquals(listOf(r1, r2), items.ids())
        val first = items[0]
        assertEquals(listOf(a, b, late), first["replies"].ids())
        assertEquals(listOf(a1), first["replies"][0]["replies"].ids())
        assertEquals(listOf(a1x), first["replies"][0]["replies"][0]["replies"].ids())
        assertEquals(0, first["replies"][1]["replies"].size())
        assertEquals(listOf(r2a), items[1]["replies"].ids())
        assertEquals(
            listOf(
                1,
                2,
                3,
                4,
            ),
            listOf(
                first["depth"],
                first["replies"][0]["depth"],
                first["replies"][0]["replies"][0]["depth"],
                first["replies"][0]["replies"][0]["replies"][0]["depth"],
            ).map {
                it.asInt()
            },
        )
        assertEquals("ana", first["author"]["nickname"].asString())
        assertEquals("beto", first["replies"][0]["author"]["nickname"].asString())
        assertEquals(r1, first["replies"][0]["parentId"].asString())
    }

    @Test
    fun `criterion 28 - only the comments of the asked post are listed`() {
        val postA = newPost()
        val postB = newPost()
        val inA = add(postA, "em A")
        add(postB, "em B")
        assertEquals(listOf(inA), page(postA)["items"].ids())
    }

    @Test
    fun `criterion 28 - 25 roots with limit 20 give 20 then 5, without repeating or skipping`() {
        val postId = newPost()
        val roots = List(25) { add(postId, "raiz $it") }
        // A reply must not count as a root nor shift the pagination.
        add(postId, "resposta", roots[3])

        val first = page(postId, "?limit=20")
        assertEquals(roots.take(20), first["items"].ids())
        val cursor = first["nextCursor"].asString()
        assertNotNull(cursor)
        val second = page(postId, "?limit=20&cursor=$cursor")
        assertEquals(roots.drop(20), second["items"].ids())
        assertNull(second["nextCursor"].takeUnless { it.isNull })
        // Default page size is 20.
        assertEquals(20, page(postId)["items"].size())
    }

    @Test
    fun `criterion 28 - a page that ends exactly on the last root has no next cursor`() {
        val postId = newPost()
        val roots = List(3) { add(postId, "raiz $it") }
        val all = page(postId, "?limit=3")
        assertEquals(roots, all["items"].ids())
        assertEquals(true, all["nextCursor"].isNull)
        val partial = page(postId, "?limit=2")
        assertEquals(roots.take(2), partial["items"].ids())
        assertEquals(
            listOf(roots[2]),
            page(postId, "?limit=2&cursor=${partial["nextCursor"].asString()}")["items"].ids(),
        )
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
    fun `criterion 28 - a tampered cursor is 400 invalid_cursor`() {
        val postId = newPost()
        val notUuid = Base64.getUrlEncoder().withoutPadding().encodeToString("hello".toByteArray())
        for (cursor in listOf("%%%", "abc", notUuid, "")) {
            list(postId, "?cursor=$cursor").isProblem(400, "invalid_cursor")
        }
    }

    // --- criterion 29

    @Test
    fun `criterion 29 - a deleted or removed comment keeps its place, replies and score with no body or author`() {
        for (status in listOf("DELETED_BY_AUTHOR", "REMOVED_BY_MODERATOR")) {
            val postId = newPost()
            val before = add(postId, "antes")
            val root = add(postId, "vai sumir")
            val child = add(postId, "resposta", root)
            val grandchild = add(postId, "neta", child)
            val after = add(postId, "depois")
            jdbc.update("UPDATE comment SET score = 7 WHERE id = ?", UUID.fromString(child))
            setStatus(child, status)

            val items = page(postId)["items"]
            assertEquals(listOf(before, root, after), items.ids())
            val placeholder = items[1]["replies"][0]
            assertEquals(child, placeholder["id"].asString())
            assertEquals(2, placeholder["depth"].asInt())
            assertEquals(root, placeholder["parentId"].asString())
            assertEquals(status, placeholder["status"].asString())
            assertEquals(true, placeholder["body"].isNull)
            assertEquals(true, placeholder["author"].isNull)
            assertEquals(7, placeholder["score"].asInt())
            assertEquals(listOf(grandchild), placeholder["replies"].ids())
            assertEquals("neta", placeholder["replies"][0]["body"].asString())
            // The siblings around it are untouched.
            assertEquals("vai sumir", items[1]["body"].asString())
        }
    }

    @Test
    fun `criterion 29 - a placeholder root also keeps its replies`() {
        val postId = newPost()
        val root = add(postId, "raiz apagada")
        add(postId, "resposta", root)
        setStatus(root, "DELETED_BY_AUTHOR")
        val item = page(postId)["items"][0]
        assertEquals(root, item["id"].asString())
        assertEquals(true, item["body"].isNull)
        assertEquals(true, item["author"].isNull)
        assertEquals(1, item["replies"].size())
    }

    // --- criterion 30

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
    fun `criterion 30 - a comment that is not active is 409 content_removed for its author, on edit and delete`() {
        val postId = newPost()
        val auth = bearer("STUDENT")
        val gone = add(postId, "já apagado", auth = auth)
        remove(gone, auth).andExpect { status { isNoContent() } }
        edit(gone, auth, json("body" to "volta")).isProblem(409, "content_removed")
        remove(gone, auth).isProblem(409, "content_removed")

        val removed = add(postId, "removido", auth = auth)
        setStatus(removed, "REMOVED_BY_MODERATOR")
        edit(removed, auth, json("body" to "volta")).isProblem(409, "content_removed")
        remove(removed, auth).isProblem(409, "content_removed")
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
}
