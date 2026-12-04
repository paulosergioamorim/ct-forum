package br.edu.ctforum.integration.content.post

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import jakarta.persistence.EntityManagerFactory
import org.hibernate.SessionFactory
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActionsDsl
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Base64
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Sort `hot` (plan feed-hot). */
@IntegrationTest
@Import(TestJwtConfig::class)
class FeedHotTest {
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
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = roles.toList())}"

    private fun json(vararg fields: Pair<String, Any?>) = mapper.writeValueAsString(mapOf(*fields))

    private fun createCategory(): String {
        val id = UUID.randomUUID().toString().replace("-", "")
        val response =
            mvc
                .post("/api/v1/categories") {
                    header("Authorization", admin)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("name" to "hot$id", "slug" to "hot${id.take(20)}")
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    /** One instant for the whole test, so posts of the same age have exactly the same `created_at`. */
    private val now = Instant.now().truncatedTo(ChronoUnit.SECONDS)

    /** Creates a post, then sets its score and age straight in the database. */
    private fun post(
        title: String,
        score: Int = 0,
        ageDays: Long = 0,
    ): String {
        val response =
            mvc
                .post("/api/v1/categories/$categoryId/posts") {
                    header("Authorization", bearer("STUDENT"))
                    contentType = MediaType.APPLICATION_JSON
                    content = json("title" to title, "body" to "corpo")
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        val id = mapper.readTree(response.contentAsString)["id"].asString()
        jdbc.update(
            "UPDATE post SET score = ?, created_at = ? WHERE id = ?",
            score,
            OffsetDateTime.ofInstant(now.minus(ageDays, ChronoUnit.DAYS), ZoneOffset.UTC),
            UUID.fromString(id),
        )
        return id
    }

    private fun hot(query: String = "") = mvc.get("/api/v1/categories/$categoryId/posts?sort=hot$query") { header("Authorization", reader) }

    private fun JsonNode.ids(): List<String> =
        this["items"]
            .iterator()
            .asSequence()
            .map { it["id"].asString() }
            .toList()

    private fun ResultActionsDsl.body(): JsonNode = mapper.readTree(andReturn().response.contentAsString)

    private fun ResultActionsDsl.isProblem(
        expected: Int,
        code: String,
    ) = andExpect {
        status { isEqualTo(expected) }
        jsonPath("$.code") { value(code) }
    }

    @Test
    fun `criterion 1 - at the same age the higher score comes first`() {
        val ten = post("dez", score = 10)
        val zero = post("zero")
        val hundred = post("cem", score = 100)

        assertEquals(listOf(hundred, ten, zero), hot().body().ids())
    }

    @Test
    fun `criterion 1 - one day weighs as much as ten times the score`() {
        val oldHundred = post("cem de ontem", score = 100, ageDays = 1)
        val newOne = post("um de hoje", score = 1)
        val oldFive = post("cinco de ontem", score = 5, ageDays = 1)

        assertEquals(listOf(oldHundred, newOne, oldFive), hot().body().ids())
    }

    @Test
    fun `criterion 1 - two days outweigh a score of 50`() {
        val old = post("cinquenta de anteontem", score = 50, ageDays = 2)
        val fresh = post("zero de hoje")

        assertEquals(listOf(fresh, old), hot().body().ids())
    }

    @Test
    fun `criteria 2 and 3 - a negative score sinks, and -1, 0 and 1 tie with the newest id first`() {
        // Created from the highest score to the lowest, so "newest id first" is the opposite of "highest score first".
        val one = post("mais um", score = 1)
        val zero = post("zero")
        val minusOne = post("menos um", score = -1)
        val minusTen = post("menos dez", score = -10)

        assertEquals(listOf(minusOne, zero, one, minusTen), hot().body().ids())
    }

    @Test
    fun `criterion 1 - hot_rank is the signed log of the score plus days since 2026`() {
        val expected = mapOf(100 to 12.0, 1 to 10.0, 0 to 10.0, -1000 to 7.0)

        for ((score, rank) in expected) {
            val id = post("score $score", score = score)
            // Ten days after the fixed instant of the formula (AD-045).
            jdbc.update("UPDATE post SET created_at = TIMESTAMPTZ '2026-01-11 00:00:00+00' WHERE id = ?", UUID.fromString(id))
            val stored = jdbc.queryForObject("SELECT hot_rank FROM post WHERE id = ?", Double::class.java, UUID.fromString(id))
            assertEquals(rank, requireNotNull(stored), 1e-9, "score $score")
        }
    }

    @Test
    fun `criterion 4 - votes made through the API drive the order`() {
        val first = post("primeiro")
        val second = post("segundo")
        val third = post("terceiro")

        fun vote(
            id: String,
            value: Int,
        ) = mvc
            .put("/api/v1/posts/$id/vote") {
                header("Authorization", bearer("STUDENT"))
                contentType = MediaType.APPLICATION_JSON
                content = json("value" to value)
            }.andExpect { status { isOk() } }

        repeat(2) { vote(first, 1) }
        repeat(2) { vote(third, -1) }

        assertEquals(listOf(first, second, third), hot().body().ids())
    }

    @Test
    fun `criterion 5 - period does not change the hot feed`() {
        val ancient = post("antigo", ageDays = 40)
        val fresh = post("novo")

        for (query in listOf("", "&period=day", "&period=week", "&period=month", "&period=all")) {
            assertEquals(listOf(fresh, ancient), hot(query).body().ids(), query)
        }
    }

    @Test
    fun `criterion 6 - a bad period or limit is validation_failed`() {
        hot("&period=year").isProblem(400, "validation_failed")
        hot("&limit=0").isProblem(400, "validation_failed")
        hot("&limit=51").isProblem(400, "validation_failed")
    }

    @Test
    fun `criterion 7 - only active posts of the category are listed`() {
        val keep = post("fica")
        val removed = post("removido", score = 9)
        val deleted = post("apagado", score = 9)
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", UUID.fromString(removed))
        jdbc.update("UPDATE post SET status = 'DELETED_BY_AUTHOR' WHERE id = ?", UUID.fromString(deleted))
        val elsewhere = post("de outra categoria", score = 9)
        jdbc.update("UPDATE post SET category_id = ? WHERE id = ?", UUID.fromString(createCategory()), UUID.fromString(elsewhere))

        assertEquals(listOf(keep), hot().body().ids())
    }

    private fun cursorOf(query: String) =
        mvc
            .get("/api/v1/categories/$categoryId/posts$query") { header("Authorization", reader) }
            .body()["nextCursor"]
            .asString()

    @Test
    fun `criteria 8 and 9 - 45 posts with limit 20 give pages of 20, 20 and 5, ties across the boundaries`() {
        // Five posts at each of nine ages: ties of `hot_rank` straddle the page boundaries when limit is 7 too.
        val ids = List(45) { post("post $it", ageDays = (it / 5).toLong()) }
        val expected = ids.chunked(5).flatMap { it.reversed() }

        for ((limit, sizes) in listOf(20 to listOf(20, 20, 5), 7 to listOf(7, 7, 7, 7, 7, 7, 3))) {
            val pages = mutableListOf(hot("&limit=$limit").body())
            while (!pages.last()["nextCursor"].isNull) {
                pages.add(hot("&limit=$limit&cursor=${pages.last()["nextCursor"].asString()}").body())
            }
            assertEquals(sizes, pages.map { it["items"].size() })
            assertEquals(expected, pages.flatMap { it.ids() })
        }
    }

    @Test
    fun `criterion 7 - later pages leave out removed, deleted and other categories' posts`() {
        val last = post("ultimo", ageDays = 3)
        val removed = post("removido", ageDays = 2)
        val deleted = post("apagado", ageDays = 2)
        val elsewhere = post("de outra categoria", ageDays = 2)
        val first = post("primeiro")
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", UUID.fromString(removed))
        jdbc.update("UPDATE post SET status = 'DELETED_BY_AUTHOR' WHERE id = ?", UUID.fromString(deleted))
        jdbc.update("UPDATE post SET category_id = ? WHERE id = ?", UUID.fromString(createCategory()), UUID.fromString(elsewhere))

        val page = hot("&limit=1").body()
        assertEquals(listOf(first), page.ids())
        val cursor = page["nextCursor"].asString()
        assertTrue(String(Base64.getUrlDecoder().decode(cursor)).startsWith("hot:"))
        assertEquals(listOf(last), hot("&limit=10&cursor=$cursor").body().ids())
    }

    @Test
    fun `criterion 9 - an empty category has no items and no cursor`() {
        val page = hot().body()

        assertEquals(0, page["items"].size())
        assertTrue(page["nextCursor"].isNull)
    }

    @Test
    fun `criterion 10 - cursors of new and top, and any other text, are invalid_cursor on hot`() {
        post("post a")
        post("post b")
        val garbage = listOf("abc", "hot:1.0:not-a-uuid", "hot:NaN:${UUID.randomUUID()}", "hot:1E999:${UUID.randomUUID()}")
        val encoded = garbage.map { Base64.getUrlEncoder().withoutPadding().encodeToString(it.toByteArray()) }

        for (bad in listOf(cursorOf("?limit=1"), cursorOf("?sort=top&limit=1"), "%%%") + encoded) {
            hot("&cursor=$bad").isProblem(400, "invalid_cursor")
        }
    }

    @Test
    fun `criterion 11 - a hot cursor on new or top is invalid_cursor`() {
        post("post a")
        post("post b")
        val cursor = cursorOf("?sort=hot&limit=1")

        for (sort in listOf("new", "top")) {
            mvc
                .get("/api/v1/categories/$categoryId/posts?sort=$sort&cursor=$cursor") { header("Authorization", reader) }
                .isProblem(400, "invalid_cursor")
        }
    }

    @Test
    fun `criterion 12 - a hot page of 20 posts by 20 authors costs the same statements as a page of 1`() {
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true
        post("Primeiro", score = 1)
        stats.clear()
        hot("&limit=1").andExpect { status { isOk() } }
        val onePost = stats.prepareStatementCount

        repeat(19) { post("Autor distinto $it", score = it) }
        stats.clear()
        val page = hot("&limit=20").andExpect { status { isOk() } }.body()
        val twentyPosts = stats.prepareStatementCount

        assertEquals(20, page["items"].size())
        // category exists + posts + authors (one batch) + the reader's votes (one batch)
        assertEquals(4, onePost)
        assertEquals(onePost, twentyPosts)
    }
}
