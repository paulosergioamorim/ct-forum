package br.edu.ctforum.content.post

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
import java.util.UUID
import kotlin.test.assertEquals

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
        val minusOne = post("menos um", score = -1)
        val zero = post("zero")
        val one = post("mais um", score = 1)
        val minusTen = post("menos dez", score = -10)

        assertEquals(listOf(one, zero, minusOne, minusTen), hot().body().ids())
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
}
