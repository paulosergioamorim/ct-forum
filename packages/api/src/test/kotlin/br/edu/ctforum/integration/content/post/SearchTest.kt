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
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import org.springframework.test.web.servlet.put
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.util.Base64
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Criteria 7-15 (S2). */
@IntegrationTest
@Import(TestJwtConfig::class)
class SearchTest {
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

    private fun bearer(
        vararg roles: String,
        sub: UUID = UUID.randomUUID(),
    ) = "Bearer ${TestTokens.token(sub = sub.toString(), username = "u_${sub.toString().take(8)}", roles = roles.toList())}"

    private fun json(vararg fields: Pair<String, Any?>) = mapper.writeValueAsString(mapOf(*fields))

    /** Letters only, so the Portuguese stemmer leaves a token no other test uses. */
    private fun token(): String =
        "qz" +
            UUID
                .randomUUID()
                .toString()
                .filter { it.isLetter() }
                .take(10)

    private fun category(): String {
        val id = UUID.randomUUID().toString().replace("-", "")
        val response =
            mvc
                .post("/api/v1/categories") {
                    header("Authorization", admin)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("name" to "sr$id", "slug" to "sr${id.take(20)}")
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun publish(
        category: String,
        title: String,
        body: String = "",
        auth: String = bearer("STUDENT"),
    ): String {
        val response =
            mvc
                .post("/api/v1/categories/$category/posts") {
                    header("Authorization", auth)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("title" to title, "body" to body)
                }.andExpect { status { isCreated() } }
                .andReturn()
                .response
        return mapper.readTree(response.contentAsString)["id"].asString()
    }

    private fun search(
        query: String,
        auth: String = reader,
    ) = mvc.get("/api/v1/posts/search$query") { header("Authorization", auth) }

    /** [text] goes through URI variable encoding, so spaces reach the API as spaces. */
    private fun searchText(text: String) = mvc.get("/api/v1/posts/search?q={q}", text) { header("Authorization", reader) }

    private fun ResultActionsDsl.body(): JsonNode = mapper.readTree(andReturn().response.contentAsString)

    private fun JsonNode.ids(): List<String> =
        this["items"]
            .iterator()
            .asSequence()
            .map { it["id"].asString() }
            .toList()

    private fun ResultActionsDsl.isProblem(
        status: Int,
        code: String,
    ) = andExpect {
        status { isEqualTo(status) }
        content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
        jsonPath("$.code") { value(code) }
    }

    @Test
    fun `criterion 7 - stems match, other words do not, and the hit has the documented shape`() {
        val cat = category()
        val word = token()
        val hit = publish(cat, "Aulas de $word")
        publish(cat, "Calendário de provas")
        val page = search("?q=$word&categoryId=$cat").andExpect { status { isOk() } }.body()
        assertEquals(listOf(hit), page.ids())
        val item = page["items"][0]
        assertEquals(cat, item["categoryId"].asString())
        assertNotNull(item["author"]["nickname"].asString())
        assertEquals(0, item["score"].asInt())
        assertNotNull(item["createdAt"])
        assertNull(page["nextCursor"].takeUnless { it.isNull })

        val stem = publish(cat, "Aulas de cálculo $word")
        val aula = search("?q=aula&categoryId=$cat").body().ids()
        assertEquals(setOf(hit, stem), aula.toSet())
    }

    @Test
    fun `criterion 7 - a match in the body counts, more relevant first, ties by id descending`() {
        val cat = category()
        val word = token()
        val weak = publish(cat, "Um assunto $word", "sem mais nada")
        val strong = publish(cat, word, "$word $word $word")
        assertEquals(listOf(strong, weak), search("?q=$word&categoryId=$cat").body().ids())

        val tieWord = token()
        val a = publish(cat, "Empate $tieWord")
        val b = publish(cat, "Empate $tieWord")
        assertEquals(listOf(b, a), search("?q=$tieWord&categoryId=$cat").body().ids())
    }

    @Test
    fun `criterion 7 - a word only in the body finds the post`() {
        val cat = category()
        val word = token()
        val id = publish(cat, "Título sem a palavra", "corpo com $word")
        assertEquals(listOf(id), search("?q=$word&categoryId=$cat").body().ids())
    }

    @Test
    fun `criterion 7 - accents do not matter, in either direction`() {
        val cat = category()
        val word = token()
        val accented = publish(cat, "Cálculo e avaliação $word")
        val plain = publish(cat, "Calculo e avaliacao $word")
        val both = setOf(accented, plain)
        assertEquals(both, search("?q=calculo&categoryId=$cat").body().ids().toSet())
        assertEquals(both, search("?q=cálculo&categoryId=$cat").body().ids().toSet())
        assertEquals(both, search("?q=avaliacao&categoryId=$cat").body().ids().toSet())
    }

    @Test
    fun `criterion 8 - categoryId filters and an unknown category is 404`() {
        val one = category()
        val two = category()
        val word = token()
        val inOne = publish(one, word)
        val inTwo = publish(two, word)
        assertEquals(listOf(inOne), search("?q=$word&categoryId=$one").body().ids())
        assertEquals(setOf(inOne, inTwo), search("?q=$word").body().ids().toSet())
        search("?q=$word&categoryId=${UUID.randomUUID()}").isProblem(404, "category_not_found")
    }

    @Test
    fun `criterion 9 - deleted and removed posts are out, posts of a banned author stay`() {
        val cat = category()
        val word = token()
        val authorSub = UUID.randomUUID()
        val author = bearer("STUDENT", sub = authorSub)
        val kept = publish(cat, word, auth = author)
        val deleted = publish(cat, word)
        val removed = publish(cat, word)
        jdbc.update("UPDATE post SET status = 'DELETED_BY_AUTHOR' WHERE id = ?", UUID.fromString(deleted))
        jdbc.update("UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = ?", UUID.fromString(removed))
        mvc
            .put("/api/v1/moderation/users/$authorSub/ban") {
                header("Authorization", bearer("MODERATOR"))
                contentType = MediaType.APPLICATION_JSON
                content = json("reason" to "spam")
            }.andExpect { status { isNoContent() } }
        assertEquals(listOf(kept), search("?q=$word&categoryId=$cat").body().ids())
    }

    @Test
    fun `criterion 10 - an edit moves the post to its new text at once`() {
        val cat = category()
        val old = token()
        val new = token()
        val author = bearer("STUDENT")
        val id = publish(cat, "Texto $old", auth = author)
        assertEquals(listOf(id), search("?q=$old&categoryId=$cat").body().ids())
        mvc
            .patch("/api/v1/posts/$id") {
                header("Authorization", author)
                contentType = MediaType.APPLICATION_JSON
                content = json("title" to "Texto $new")
            }.andExpect { status { isOk() } }
        assertEquals(emptyList(), search("?q=$old&categoryId=$cat").body().ids())
        assertEquals(listOf(id), search("?q=$new&categoryId=$cat").body().ids())
    }

    @Test
    fun `criterion 11 - q is 2 to 100 characters after trim`() {
        search("").isProblem(400, "validation_failed")
        search("?q=").isProblem(400, "validation_failed")
        searchText("  ").isProblem(400, "validation_failed")
        search("?q=a").isProblem(400, "validation_failed")
        searchText(" a ").isProblem(400, "validation_failed")
        search("?q=ab").andExpect { status { isOk() } }
        search("?q=${"a".repeat(100)}").andExpect { status { isOk() } }
        search("?q=${"a".repeat(101)}").isProblem(400, "validation_failed")
    }

    @Test
    fun `criterion 12 - pages follow the cursor without repeating or skipping, limit is 1 to 50`() {
        val cat = category()
        val word = token()
        val ids = mutableListOf<String>()
        repeat(3) { ids += publish(cat, "$word $word") }
        repeat(4) { ids += publish(cat, "Texto $word") }
        val all = search("?q=$word&categoryId=$cat&limit=50").body().ids()
        assertEquals(7, all.size)
        assertEquals(ids.toSet(), all.toSet())

        val seen = mutableListOf<String>()
        var cursor: String? = null
        var pages = 0
        do {
            val page = search("?q=$word&categoryId=$cat&limit=3" + (cursor?.let { "&cursor=$it" } ?: "")).body()
            seen += page.ids()
            cursor = page["nextCursor"].takeUnless { it.isNull }?.asString()
            pages++
        } while (cursor != null)
        assertEquals(3, pages)
        assertEquals(all, seen)

        search("?q=$word&limit=0").isProblem(400, "validation_failed")
        search("?q=$word&limit=51").isProblem(400, "validation_failed")
        search("?q=$word&cursor=%%%").isProblem(400, "invalid_cursor")
        val wrong = Base64.getUrlEncoder().withoutPadding().encodeToString("x:${UUID.randomUUID()}".toByteArray())
        search("?q=$word&cursor=$wrong").isProblem(400, "invalid_cursor")
        val withoutRank = Base64.getUrlEncoder().withoutPadding().encodeToString(UUID.randomUUID().toString().toByteArray())
        search("?q=$word&cursor=$withoutRank").isProblem(400, "invalid_cursor")
    }

    @Test
    fun `criterion 13 - no match is 200 with an empty page`() {
        search("?q=${token()}")
            .andExpect {
                status { isOk() }
                jsonPath("$.items.length()") { value(0) }
                jsonPath("$.nextCursor") { value(null) }
            }
    }

    @Test
    fun `criterion 14 - a page of 20 posts by 20 authors costs the same statements as a page of 1`() {
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true
        val cat = category()
        val word = token()
        publish(cat, word)
        stats.clear()
        search("?q=$word&categoryId=$cat&limit=1").andExpect { status { isOk() } }
        val onePost = stats.prepareStatementCount

        repeat(19) { publish(cat, "$word $it") }
        stats.clear()
        val page = search("?q=$word&categoryId=$cat&limit=20").andExpect { status { isOk() } }.body()
        val twentyPosts = stats.prepareStatementCount

        assertEquals(20, page["items"].size())
        // category exists + search + authors (one batch)
        assertEquals(3, onePost)
        assertEquals(onePost, twentyPosts)
    }

    @Test
    fun `criterion 15 - no token is 401`() {
        mvc.get("/api/v1/posts/search?q=aula").andExpect { status { isUnauthorized() } }
    }
}
