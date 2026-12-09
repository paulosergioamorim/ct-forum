package br.edu.ctforum.integration.content.post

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
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** `PostController`: HTTP contract of posts, feed and search. */
@IntegrationTest
@Import(TestJwtConfig::class)
class PostControllerTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    private val admin = bearer("ADMIN")
    private val reader = bearer("STUDENT")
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
                    content = json("name" to "cat$id", "slug" to "cat${id.take(20)}")
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun createPost(
        auth: String,
        body: String,
        category: Any = categoryId,
    ) = mvc.post("/api/v1/categories/$category/posts") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private fun publish(
        auth: String,
        title: String = "Um título",
        body: String? = "corpo",
    ): String {
        val response = createPost(auth, json("title" to title, "body" to body)).andExpect { status { isCreated() } }.andReturn().response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun edit(
        id: Any,
        auth: String,
        body: String,
    ) = mvc.patch("/api/v1/posts/$id") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = body
    }

    private fun remove(
        id: Any,
        auth: String,
    ) = mvc.delete("/api/v1/posts/$id") { header("Authorization", auth) }

    private fun fetch(
        id: Any,
        auth: String,
    ) = mvc.get("/api/v1/posts/$id") { header("Authorization", auth) }

    private fun ResultActionsDsl.isValidationFailed() =
        andExpect {
            status { isBadRequest() }
            content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
            jsonPath("$.code") { value("validation_failed") }
        }

    /** The feed of the test category; [query] starts with `?`, as for [listAll]. */
    private fun feed(query: String = "") =
        mvc.get("/api/v1/posts?categoryId=$categoryId${query.replaceFirst('?', '&')}") { header("Authorization", reader) }

    private fun ResultActionsDsl.isProblem(
        status: Int,
        code: String,
    ) = andExpect {
        status { isEqualTo(status) }
        content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
        jsonPath("$.code") { value(code) }
    }

    @Test
    fun `criterion 10 - a user who never called me publishes a post and gets the full Post shape`() {
        val sub = UUID.randomUUID()
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM user_profile WHERE sub = ?", Int::class.java, sub))
        val auth = bearer("STUDENT", sub = sub, username = "Ana.Lima")
        val response =
            createPost(auth, json("title" to "Primeiro post", "body" to "olá"))
                .andExpect {
                    status { isCreated() }
                    jsonPath("$.categoryId") { value(categoryId) }
                    jsonPath("$.title") { value("Primeiro post") }
                    jsonPath("$.body") { value("olá") }
                    jsonPath("$.status") { value("ACTIVE") }
                    jsonPath("$.score") { value(0) }
                    jsonPath("$.myVote") { value(0) }
                    jsonPath("$.editedAt") { value(null) }
                    jsonPath("$.author.id") { value(sub.toString()) }
                    jsonPath("$.author.nickname") { value("ana_lima") }
                    jsonPath("$.createdAt") { exists() }
                }.andReturn()
                .response.contentAsString
        val id = UUID.fromString(mapper.readTree(response)["id"].asString())
        assertEquals(7, id.version())
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM user_profile WHERE sub = ?", Int::class.java, sub))
        assertEquals(sub, jdbc.queryForObject("SELECT author_sub FROM post WHERE id = ?", UUID::class.java, id))
    }

    @Test
    fun `criterion 10 - a banned user cannot publish and gets user_banned before validation`() {
        val sub = UUID.randomUUID()
        val auth = bearer("STUDENT", sub = sub)
        publish(auth)
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", sub)
        createPost(auth, "{}").andExpect {
            status { isForbidden() }
            jsonPath("$.code") { value("user_banned") }
        }
    }

    @Test
    fun `criterion 10 - no token is 401`() {
        mvc
            .post("/api/v1/categories/$categoryId/posts") {
                contentType = MediaType.APPLICATION_JSON
                content = json("title" to "Sem token")
            }.andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `criterion 11 - title is 3 to 150 characters after trim`() {
        val auth = bearer("STUDENT")
        createPost(auth, json("title" to "  ab ")).isValidationFailed()
        createPost(auth, json("title" to "   ")).isValidationFailed()
        createPost(auth, json("title" to "a".repeat(2))).isValidationFailed()
        createPost(auth, json("title" to "abc")).andExpect { status { isCreated() } }
        createPost(auth, json("title" to "t".repeat(150))).andExpect { status { isCreated() } }
        createPost(auth, json("title" to "t".repeat(151))).isValidationFailed()
        createPost(auth, json("title" to "  ${"t".repeat(150)}  "))
            .andExpect {
                status { isCreated() }
                jsonPath("$.title") { value("t".repeat(150)) }
            }
        createPost(auth, "{}").isValidationFailed()
    }

    @Test
    fun `criterion 11 - body is at most 10000 characters and an absent body becomes empty`() {
        val auth = bearer("STUDENT")
        createPost(auth, json("title" to "Sem corpo"))
            .andExpect {
                status { isCreated() }
                jsonPath("$.body") { value("") }
            }
        createPost(auth, json("title" to "Corpo máximo", "body" to "b".repeat(10000))).andExpect { status { isCreated() } }
        createPost(auth, json("title" to "Corpo demais", "body" to "b".repeat(10001))).isValidationFailed()
    }

    @Test
    fun `criterion 13 - any logged in user reads a post, an unknown id is 404 post_not_found`() {
        val id = publish(bearer("STUDENT", username = "writer"), title = "Leitura", body = "texto")
        fetch(id, bearer("STUDENT")).andExpect {
            status { isOk() }
            jsonPath("$.id") { value(id) }
            jsonPath("$.title") { value("Leitura") }
            jsonPath("$.body") { value("texto") }
            jsonPath("$.author.nickname") { value("writer") }
            jsonPath("$.score") { value(0) }
            jsonPath("$.myVote") { value(0) }
        }
        fetch(UUID.randomUUID(), bearer("STUDENT")).andExpect {
            status { isNotFound() }
            jsonPath("$.code") { value("post_not_found") }
        }
        mvc.get("/api/v1/posts/$id").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `criterion 14 - the limits of criterion 11 hold on edit, and a body with neither field is 400`() {
        val auth = bearer("STUDENT")
        val id = publish(auth)
        edit(id, auth, json("title" to "ab")).isValidationFailed()
        edit(id, auth, json("title" to "  ab ")).isValidationFailed()
        edit(id, auth, json("title" to "t".repeat(151))).isValidationFailed()
        edit(id, auth, json("body" to "b".repeat(10001))).isValidationFailed()
        edit(id, auth, json("title" to "abc")).andExpect { status { isOk() } }
        edit(id, auth, json("title" to "t".repeat(150))).andExpect { status { isOk() } }
        edit(id, auth, json("body" to "b".repeat(10000))).andExpect { status { isOk() } }
        edit(id, auth, "{}").isValidationFailed()
        edit(id, auth, json("slug" to "x")).isValidationFailed()
    }

    @Test
    fun `criterion 15 - anyone but the author gets 403 not_author on edit and delete, moderator and admin included`() {
        val id = publish(bearer("STUDENT"), title = "Meu post")
        for (other in listOf(bearer("STUDENT"), bearer("STUDENT", "MODERATOR"), bearer("STUDENT", "ADMIN"))) {
            edit(id, other, json("title" to "Sequestrado")).andExpect {
                status { isForbidden() }
                jsonPath("$.code") { value("not_author") }
            }
            remove(id, other).andExpect {
                status { isForbidden() }
                jsonPath("$.code") { value("not_author") }
            }
        }
        fetch(id, admin).andExpect {
            jsonPath("$.title") { value("Meu post") }
            jsonPath("$.status") { value("ACTIVE") }
        }
    }

    @Test
    fun `criterion 18 - without parameters the feed has up to 20 PostSummary, newest first, and no body`() {
        val ids = List(25) { publish(bearer("STUDENT"), title = "Post $it") }
        val page =
            feed()
                .andExpect {
                    status { isOk() }
                    jsonPath("$.items.length()") { value(20) }
                    jsonPath("$.items[0].title") { value("Post 24") }
                    jsonPath("$.items[0].status") { value("ACTIVE") }
                    jsonPath("$.items[0].score") { value(0) }
                    jsonPath("$.items[0].myVote") { value(0) }
                    jsonPath("$.items[0].categoryId") { value(categoryId) }
                    jsonPath("$.items[0].author.nickname") { exists() }
                    jsonPath("$.items[0].createdAt") { exists() }
                    jsonPath("$.items[0].editedAt") { value(null) }
                    jsonPath("$.items[0].body") { doesNotExist() }
                }.andReturn()
                .response.contentAsString
        val read = mapper.readTree(page)
        assertEquals(
            ids.reversed().take(20),
            read["items"]
                .iterator()
                .asSequence()
                .map { it["id"].asString() }
                .toList(),
        )
        assertNotNull(read["nextCursor"].asString())
    }

    @Test
    fun `criterion 18 - an unknown category is 404 category_not_found and no token is 401`() {
        mvc
            .get("/api/v1/posts?categoryId=${UUID.randomUUID()}") { header("Authorization", reader) }
            .isProblem(404, "category_not_found")
        mvc.get("/api/v1/posts?categoryId=$categoryId").andExpect { status { isUnauthorized() } }
    }

    private fun listAll(query: String = "") = mvc.get("/api/v1/posts$query") { header("Authorization", reader) }

    @Test
    fun `web-feed-post criteria 1-3 - the list without a category answers 200 with PostSummary that carry the counts and the preview`() {
        val id = publish(bearer("STUDENT"), title = "Para todos")
        listAll().andExpect {
            status { isOk() }
            jsonPath("$.items[?(@.id == '$id')].commentCount") { value(0) }
            jsonPath("$.items[?(@.id == '$id')].attachmentCount") { value(0) }
            jsonPath("$.items[?(@.id == '$id')].preview") { value("corpo") }
        }
    }

    @Test
    fun `web-feed-post criterion 9 - a post says how many comments it has, in any state`() {
        val id = publish(bearer("STUDENT"), title = "Com conversa")
        fetch(id, reader).andExpect { jsonPath("$.commentCount") { value(0) } }
        val comment = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO comment (id, post_id, root_id, depth, author_sub, body, status, created_at) " +
                "SELECT ?, id, ?, 1, author_sub, 'oi', 'REMOVED_BY_MODERATOR', now() FROM post WHERE id = ?",
            comment,
            comment,
            UUID.fromString(id),
        )
        fetch(id, reader).andExpect { jsonPath("$.commentCount") { value(1) } }
    }

    @Test
    fun `web-feed-post criterion 2 - categoryId filters, an unknown one is 404, a bad limit or cursor is 400, no token is 401`() {
        val id = publish(bearer("STUDENT"), title = "Desta categoria")
        listAll("?categoryId=$categoryId").andExpect { jsonPath("$.items[0].id") { value(id) } }
        listAll("?categoryId=${UUID.randomUUID()}").isProblem(404, "category_not_found")
        listAll("?limit=51").isProblem(400, "validation_failed")
        listAll("?cursor=xx").isProblem(400, "invalid_cursor")
        mvc.get("/api/v1/posts").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `criterion 19 - limit between 1 and 50 is accepted, outside it is 400 validation_failed`() {
        repeat(3) { publish(bearer("STUDENT"), title = "Post $it") }
        feed("?limit=1").andExpect { jsonPath("$.items.length()") { value(1) } }
        feed("?limit=50").andExpect { status { isOk() } }
        for (bad in listOf("0", "51", "-1", "abc", "1.5")) {
            feed("?limit=$bad").isProblem(400, "validation_failed")
        }
    }

    @Test
    fun `criterion 19 - sort must be new or top, period must be day, week, month or all`() {
        for (ok in listOf("new", "top", "hot")) feed("?sort=$ok").andExpect { status { isOk() } }
        for (bad in listOf("HOT", "NEW", "", "old")) feed("?sort=$bad").isProblem(400, "validation_failed")
        for (ok in listOf("day", "week", "month", "all")) feed("?period=$ok").andExpect { status { isOk() } }
        for (bad in listOf("year", "ALL", "")) feed("?period=$bad").isProblem(400, "validation_failed")
    }

    @Test
    fun `the query parameters of the feed reach the service, sort, period and cursor included`() {
        val old = publish(bearer("STUDENT"), title = "Antigo e votado")
        val fresh = publish(bearer("STUDENT"), title = "Novo")
        jdbc.update("UPDATE post SET score = 5, created_at = now() - INTERVAL '40 days' WHERE id = ?", UUID.fromString(old))
        feed("?sort=top&period=all").andExpect { jsonPath("$.items[0].id") { value(old) } }
        feed("?sort=top&period=month").andExpect { jsonPath("$.items[0].id") { value(fresh) } }
        feed("?sort=hot").andExpect { jsonPath("$.items[0].id") { value(fresh) } }
        val first = feed("?limit=1").andReturn().response.contentAsString
        feed("?limit=1&cursor=${mapper.readTree(first)["nextCursor"].asString()}").andExpect { jsonPath("$.items[0].id") { value(old) } }
        feed("?cursor=%%%").isProblem(400, "invalid_cursor")
    }

    @Test
    fun `search answers the page shape for q, categoryId, cursor and limit, and no token is 401`() {
        val word =
            "qz" +
                UUID
                    .randomUUID()
                    .toString()
                    .filter { it.isLetter() }
                    .take(10)
        publish(bearer("STUDENT"), title = "Um $word")
        publish(bearer("STUDENT"), title = "Outro $word")
        val first =
            mvc
                .get("/api/v1/posts/search?q=$word&categoryId=$categoryId&limit=1") { header("Authorization", reader) }
                .andExpect {
                    status { isOk() }
                    jsonPath("$.items.length()") { value(1) }
                    jsonPath("$.items[0].categoryId") { value(categoryId) }
                    jsonPath("$.items[0].author.nickname") { exists() }
                    jsonPath("$.items[0].score") { value(0) }
                    jsonPath("$.items[0].createdAt") { exists() }
                }.andReturn()
                .response.contentAsString
        mvc
            .get("/api/v1/posts/search?q=$word&limit=1&cursor=${mapper.readTree(first)["nextCursor"].asString()}") {
                header("Authorization", reader)
            }.andExpect {
                jsonPath("$.items.length()") { value(1) }
                jsonPath("$.nextCursor") { value(null) }
            }
        mvc.get("/api/v1/posts/search") { header("Authorization", reader) }.isProblem(400, "validation_failed")
    }

    @Test
    fun `criterion 15 - no token is 401`() {
        mvc.get("/api/v1/posts/search?q=aula").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `the author edits with 200 and deletes with 204, and the post reads as a placeholder`() {
        val auth = bearer("STUDENT")
        val id = publish(auth)
        edit(id, auth, json("title" to "Editado")).andExpect {
            status { isOk() }
            jsonPath("$.title") { value("Editado") }
            jsonPath("$.editedAt") { isNotEmpty() }
        }
        remove(id, auth).andExpect { status { isNoContent() } }
        fetch(id, auth).andExpect {
            jsonPath("$.status") { value("DELETED_BY_AUTHOR") }
            jsonPath("$.title") { value(null) }
            jsonPath("$.body") { value(null) }
            jsonPath("$.author") { value(null) }
        }
    }

    @Test
    fun `a body the markdown rules refuse is a 400 problem over HTTP`() {
        createPost(bearer("STUDENT"), json("title" to "Com HTML", "body" to "<b>a</b>")).andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("html_not_allowed") }
        }
    }

    @Test
    fun `a top feed without period covers one week`() {
        val old = publish(bearer("STUDENT"), title = "Oito dias")
        val fresh = publish(bearer("STUDENT"), title = "Seis dias")
        jdbc.update("UPDATE post SET created_at = now() - INTERVAL '8 days' WHERE id = ?", UUID.fromString(old))
        jdbc.update("UPDATE post SET created_at = now() - INTERVAL '6 days' WHERE id = ?", UUID.fromString(fresh))

        feed("?sort=top").andExpect {
            jsonPath("$.items.length()") { value(1) }
            jsonPath("$.items[0].id") { value(fresh) }
        }
    }

    @Test
    fun `search forwards the category filter`() {
        val word =
            "qz" +
                UUID
                    .randomUUID()
                    .toString()
                    .filter { it.isLetter() }
                    .take(10)
        val here = publish(bearer("STUDENT"), title = "Aqui $word")
        createPost(bearer("STUDENT"), json("title" to "Outra $word"), category = createCategory()).andExpect { status { isCreated() } }

        mvc.get("/api/v1/posts/search?q=$word&categoryId=$categoryId") { header("Authorization", reader) }.andExpect {
            jsonPath("$.items.length()") { value(1) }
            jsonPath("$.items[0].id") { value(here) }
        }
    }

    @Test
    fun `a post and the feed carry the vote of whoever calls`() {
        val id = publish(bearer("STUDENT"))
        mvc
            .put("/api/v1/posts/$id/vote") {
                header("Authorization", reader)
                contentType = MediaType.APPLICATION_JSON
                content = json("value" to -1)
            }.andExpect { status { isOk() } }

        fetch(id, reader).andExpect { jsonPath("$.myVote") { value(-1) } }
        feed().andExpect { jsonPath("$.items[0].myVote") { value(-1) } }
        fetch(id, bearer("STUDENT")).andExpect { jsonPath("$.myVote") { value(0) } }
    }
}
