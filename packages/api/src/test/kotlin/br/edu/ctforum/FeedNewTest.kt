package br.edu.ctforum

import jakarta.persistence.EntityManagerFactory
import org.hibernate.SessionFactory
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
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.util.Base64
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Criteria 18, 19 (limit, sort, period; `sort=top` is not built yet), 20, 22 and 23 (S4, sort `new`). */
@IntegrationTest
@Import(TestJwtConfig::class)
class FeedNewTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    @Autowired
    lateinit var entityManagerFactory: EntityManagerFactory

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
                    content = json("name" to "feed$id", "slug" to "feed${id.take(20)}")
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun publish(
        title: String,
        auth: String = bearer("STUDENT"),
        category: String = categoryId,
    ): String {
        val response =
            mvc
                .post("/api/v1/categories/$category/posts") {
                    header("Authorization", auth)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("title" to title, "body" to "corpo")
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun feed(
        query: String = "",
        auth: String = reader,
        category: Any = categoryId,
    ) = mvc.get("/api/v1/categories/$category/posts$query") { header("Authorization", auth) }

    private fun JsonNode.ids(): List<String> =
        this["items"]
            .iterator()
            .asSequence()
            .map { it["id"].asString() }
            .toList()

    private fun ResultActionsDsl.body(): JsonNode = mapper.readTree(andReturn().response.contentAsString)

    private fun ResultActionsDsl.isProblem(
        status: Int,
        code: String,
    ) = andExpect {
        status { isEqualTo(status) }
        content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
        jsonPath("$.code") { value(code) }
    }

    // --- criterion 18

    @Test
    fun `criterion 18 - without parameters the feed has up to 20 PostSummary, newest first, and no body`() {
        val ids = List(25) { publish("Post $it") }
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
                }.body()
        assertEquals(ids.reversed().take(20), page.ids())
        assertNotNull(page["nextCursor"].asString())
    }

    @Test
    fun `criterion 18 - a category without posts gives empty items and a null cursor`() {
        feed().andExpect {
            status { isOk() }
            jsonPath("$.items.length()") { value(0) }
            jsonPath("$.nextCursor") { value(null) }
        }
    }

    @Test
    fun `criterion 18 - an unknown category is 404 category_not_found and no token is 401`() {
        feed(category = UUID.randomUUID()).isProblem(404, "category_not_found")
        mvc.get("/api/v1/categories/$categoryId/posts").andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `criterion 18 - the feed shows only the posts of its own category`() {
        val other = createCategory()
        val mine = publish("Daqui")
        publish("De lá", category = other)
        assertEquals(listOf(mine), feed().body().ids())
    }

    // --- criterion 19 (new only)

    @Test
    fun `criterion 19 - limit between 1 and 50 is accepted, outside it is 400 validation_failed`() {
        repeat(3) { publish("Post $it") }
        feed("?limit=1").andExpect { jsonPath("$.items.length()") { value(1) } }
        feed("?limit=50").andExpect { status { isOk() } }
        for (bad in listOf("0", "51", "-1", "abc", "1.5")) {
            feed("?limit=$bad").isProblem(400, "validation_failed")
        }
    }

    @Test
    fun `criterion 19 - sort must be new or top, period must be day, week, month or all`() {
        feed("?sort=new").andExpect { status { isOk() } }
        for (bad in listOf("hot", "NEW", "", "old")) feed("?sort=$bad").isProblem(400, "validation_failed")
        for (ok in listOf("day", "week", "month", "all")) feed("?period=$ok").andExpect { status { isOk() } }
        for (bad in listOf("year", "ALL", "")) feed("?period=$bad").isProblem(400, "validation_failed")
    }

    @Test
    fun `criterion 19 - sort top is a valid value but is refused until the integration step builds it`() {
        // TODO(integration): replace with the criterion 21 tests once `top` exists.
        feed("?sort=top").isProblem(400, "validation_failed")
    }

    // --- criterion 20

    @Test
    fun `criterion 20 - 45 posts with limit 20 give pages of 20, 20 and 5 and a post created between pages does not repeat`() {
        val ids = List(45) { publish("Post $it") }
        val expected = ids.reversed()

        val first = feed("?limit=20").body()
        assertEquals(expected.subList(0, 20), first.ids())
        val cursor = first["nextCursor"].asString()

        val intruder = publish("Chegou no meio")

        val second = feed("?limit=20&cursor=$cursor").body()
        assertEquals(expected.subList(20, 40), second.ids())
        assertTrue(intruder !in second.ids())

        val third = feed("?limit=20&cursor=${second["nextCursor"].asString()}").body()
        assertEquals(expected.subList(40, 45), third.ids())
        assertNull(third["nextCursor"].takeUnless { it.isNull })

        // a fresh read from the start sees the intruder first
        assertEquals(intruder, feed("?limit=1").body().ids().single())
    }

    @Test
    fun `criterion 20 - a list that fits exactly in one page has no next cursor`() {
        repeat(20) { publish("Post $it") }
        feed("?limit=20").andExpect {
            jsonPath("$.items.length()") { value(20) }
            jsonPath("$.nextCursor") { value(null) }
        }
    }

    @Test
    fun `criterion 20 - a deletion between pages does not make the next page repeat or skip`() {
        val ids = List(6) { publish("Post $it") }.reversed()
        val first = feed("?limit=3").body()
        assertEquals(ids.subList(0, 3), first.ids())
        val author = bearer("STUDENT")
        val mine = publish("Efêmero", auth = author)
        mvc.delete("/api/v1/posts/$mine") { header("Authorization", author) }.andExpect { status { isNoContent() } }
        assertEquals(ids.subList(3, 6), feed("?limit=3&cursor=${first["nextCursor"].asString()}").body().ids())
    }

    @Test
    fun `criterion 20 - a tampered cursor is 400 invalid_cursor`() {
        publish("Um post")
        val url = { value: String -> Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray()) }
        val real = feed("?limit=1").body()
        val genuine = url(UUID.randomUUID().toString())
        for (bad in listOf(
            "abc!!",
            "%%%",
            "not-a-cursor",
            "",
            url("garbage"),
            url("score:${UUID.randomUUID()}"),
            url(UUID.randomUUID().toString().uppercase() + "x"),
            genuine.dropLast(3) + "!!!",
        )) {
            feed("?cursor=$bad").isProblem(400, "invalid_cursor")
        }
        feed("?cursor=$genuine").andExpect { status { isOk() } }
        assertEquals(1, real["items"].size())
    }

    // --- criterion 22

    @Test
    fun `criterion 22 - deleted and removed posts are left out of the feed and do not shrink a page`() {
        val author = bearer("STUDENT")
        val keep1 = publish("Fica 1")
        val deleted = publish("Apagado", auth = author)
        val removed = publish("Removido")
        val keep2 = publish("Fica 2")
        mvc.delete("/api/v1/posts/$deleted") { header("Authorization", author) }.andExpect { status { isNoContent() } }
        jdbc.update("update post set status = 'REMOVED_BY_MODERATOR' where id = ?", UUID.fromString(removed))

        assertEquals(listOf(keep2, keep1), feed().body().ids())
        val first = feed("?limit=1").body()
        assertEquals(listOf(keep2), first.ids())
        assertEquals(listOf(keep1), feed("?limit=1&cursor=${first["nextCursor"].asString()}").body().ids())
    }

    // --- criterion 23

    @Test
    fun `criterion 23 - each item carries the nickname of its author and the myVote of whoever reads`() {
        val ana = bearer("STUDENT", username = "ana_feed")
        val bia = bearer("STUDENT", username = "bia_feed")
        val byAna = publish("Da Ana", auth = ana)
        val byBia = publish("Da Bia", auth = bia)
        mvc
            .put("/api/v1/posts/$byAna/vote") {
                header("Authorization", reader)
                contentType = MediaType.APPLICATION_JSON
                content = json("value" to 1)
            }.andExpect { status { isOk() } }
        mvc
            .put("/api/v1/posts/$byBia/vote") {
                header("Authorization", reader)
                contentType = MediaType.APPLICATION_JSON
                content = json("value" to -1)
            }.andExpect { status { isOk() } }

        feed(auth = reader).andExpect {
            jsonPath("$.items[0].title") { value("Da Bia") }
            jsonPath("$.items[0].author.nickname") { value("bia_feed") }
            jsonPath("$.items[0].myVote") { value(-1) }
            jsonPath("$.items[0].score") { value(-1) }
            jsonPath("$.items[1].title") { value("Da Ana") }
            jsonPath("$.items[1].author.nickname") { value("ana_feed") }
            jsonPath("$.items[1].myVote") { value(1) }
            jsonPath("$.items[1].score") { value(1) }
        }
        feed(auth = bearer("STUDENT")).andExpect {
            jsonPath("$.items[0].myVote") { value(0) }
            jsonPath("$.items[1].myVote") { value(0) }
            jsonPath("$.items[1].score") { value(1) }
        }
    }

    @Test
    fun `criterion 23 - a page of 20 posts by 20 authors costs the same statements as a page of 1`() {
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true
        publish("Primeiro")
        stats.clear()
        feed("?limit=1").andExpect { status { isOk() } }
        val onePost = stats.prepareStatementCount

        repeat(19) { publish("Autor distinto $it") }
        stats.clear()
        val page = feed("?limit=20").andExpect { status { isOk() } }.body()
        val twentyPosts = stats.prepareStatementCount

        assertEquals(20, page["items"].size())
        assertEquals(
            20,
            page["items"]
                .iterator()
                .asSequence()
                .map { it["author"]["id"].asString() }
                .toSet()
                .size,
        )
        // category exists + posts + authors (one batch) + the reader's votes (one batch)
        assertEquals(4, onePost)
        assertEquals(onePost, twentyPosts)
    }
}
