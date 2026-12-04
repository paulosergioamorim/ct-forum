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
import java.util.Base64
import java.util.UUID
import kotlin.test.assertEquals

/** Criterion 21 and the `top` part of criteria 19 and 20 (S4, sort `top`). */
@IntegrationTest
@Import(TestJwtConfig::class)
class FeedTopTest {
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
                    content = json("name" to "top$id", "slug" to "top${id.take(20)}")
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    /** Creates a post, then sets its score and age straight in the database. */
    private fun post(
        title: String,
        score: Int = 0,
        ageMinutes: Long = 0,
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
            "UPDATE post SET score = ?, created_at = now() - make_interval(mins => ?) WHERE id = ?",
            score,
            ageMinutes.toInt(),
            UUID.fromString(id),
        )
        return id
    }

    private fun top(
        query: String = "",
        auth: String = reader,
    ) = mvc.get("/api/v1/categories/$categoryId/posts?sort=top$query") { header("Authorization", auth) }

    private fun JsonNode.ids(): List<String> =
        this["items"]
            .iterator()
            .asSequence()
            .map { it["id"].asString() }
            .toList()

    private fun ResultActionsDsl.body(): JsonNode = mapper.readTree(andReturn().response.contentAsString)

    private fun day(count: Int) = count * 24 * 60L

    @Test
    fun `criterion 21 - top orders by score descending and, on a tie, the newest first`() {
        val low = post("baixo", score = 1)
        val tieOld = post("empate velho", score = 5)
        val tieNew = post("empate novo", score = 5)
        val high = post("alto", score = 9)
        val negative = post("negativo", score = -2)

        assertEquals(listOf(high, tieNew, tieOld, low, negative), top().body().ids())
    }

    @Test
    fun `criterion 21 - the default period is a week`() {
        val inside = post("dentro", ageMinutes = day(6) + 23 * 60)
        post("fora", ageMinutes = day(7) + 1)

        assertEquals(listOf(inside), top().body().ids())
        assertEquals(listOf(inside), top("&period=week").body().ids())
    }

    @Test
    fun `criterion 21 - a post 7 days and 1 minute old is out of week and inside month`() {
        val old = post("velho", ageMinutes = day(7) + 1)
        assertEquals(emptyList(), top("&period=week").body().ids())
        assertEquals(listOf(old), top("&period=month").body().ids())
    }

    @Test
    fun `criterion 21 - day keeps the last 24 hours only, all keeps everything`() {
        val fresh = post("hoje", ageMinutes = 23 * 60)
        val yesterday = post("ontem", ageMinutes = day(1) + 1)
        val ancient = post("antigo", ageMinutes = day(400))

        assertEquals(listOf(fresh), top("&period=day").body().ids())
        assertEquals(setOf(fresh, yesterday, ancient), top("&period=all").body().ids().toSet())
        assertEquals(listOf(fresh, yesterday), top("&period=month").body().ids().sortedBy { listOf(fresh, yesterday).indexOf(it) })
    }

    @Test
    fun `criterion 21 - deleted and removed posts are left out of top`() {
        val keep = post("fica", score = 3)
        val gone = post("some", score = 9)
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", UUID.fromString(gone))

        assertEquals(listOf(keep), top().body().ids())
    }

    @Test
    fun `criterion 21 - votes made through the API drive the order`() {
        val first = post("primeiro")
        val second = post("segundo")
        mvc
            .put("/api/v1/posts/$second/vote") {
                header("Authorization", bearer("STUDENT"))
                contentType = MediaType.APPLICATION_JSON
                content = json("value" to 1)
            }.andExpect { status { isOk() } }

        assertEquals(listOf(second, first), top().body().ids())
    }

    @Test
    fun `criterion 20 - top pages by score and id without repeating or skipping, ties included`() {
        val ids = List(7) { post("post $it", score = if (it < 4) 5 else it) }
        val expected = top("&limit=50").body().ids()
        assertEquals(7, expected.size)

        val first = top("&limit=3").body()
        val second = top("&limit=3&cursor=${first["nextCursor"].asString()}").body()
        val third = top("&limit=3&cursor=${second["nextCursor"].asString()}").body()
        assertEquals(expected, first.ids() + second.ids() + third.ids())
        assertEquals(null, third["nextCursor"].let { if (it.isNull) null else it.asString() })
        assertEquals(ids.toSet(), expected.toSet())
    }

    @Test
    fun `criterion 20 - a new-shaped cursor on top, and a top-shaped cursor on new, are invalid_cursor`() {
        post("post a")
        post("post b")
        val newCursor =
            mvc
                .get("/api/v1/categories/$categoryId/posts?limit=1") { header("Authorization", reader) }
                .body()["nextCursor"]
                .asString()
        val topCursor = top("&limit=1").body()["nextCursor"].asString()

        top("&cursor=$newCursor").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("invalid_cursor") }
        }
        mvc
            .get("/api/v1/categories/$categoryId/posts?cursor=$topCursor") { header("Authorization", reader) }
            .andExpect {
                status { isBadRequest() }
                jsonPath("$.code") { value("invalid_cursor") }
            }
        val tampered = Base64.getUrlEncoder().withoutPadding().encodeToString("abc:not-a-uuid".toByteArray())
        top("&cursor=$tampered").andExpect {
            status { isBadRequest() }
            jsonPath("$.code") { value("invalid_cursor") }
        }
    }

    @Test
    fun `criterion 23 - a top page of 20 posts by 20 authors costs the same statements as a page of 1`() {
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true
        post("Primeiro", score = 1)
        stats.clear()
        top("&limit=1").andExpect { status { isOk() } }
        val onePost = stats.prepareStatementCount

        repeat(19) { post("Autor distinto $it", score = it) }
        stats.clear()
        val page = top("&limit=20").andExpect { status { isOk() } }.body()
        val twentyPosts = stats.prepareStatementCount

        assertEquals(20, page["items"].size())
        // category exists + posts + authors (one batch) + the reader's votes (one batch)
        assertEquals(4, onePost)
        assertEquals(onePost, twentyPosts)
    }
}
