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
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.post
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** `ReportQueueController`: HTTP contract of the moderation queue. */
@IntegrationTest
@Import(TestJwtConfig::class)
class ReportQueueControllerTest {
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
                    content = json("name" to "que$name", "slug" to "que${name.take(20)}")
                }.andExpect { status { isCreated() } },
        )
    }

    private fun publish(
        auth: String = bearer("STUDENT"),
        title: String = "Post denunciado",
        body: String = "texto do post",
    ) = idOf(
        mvc
            .post("/api/v1/categories/$categoryId/posts") {
                header("Authorization", auth)
                contentType = MediaType.APPLICATION_JSON
                content = json("title" to title, "body" to body)
            }.andExpect { status { isCreated() } },
    )

    private fun comment(
        postId: String,
        body: String = "texto do comentário",
        auth: String = bearer("STUDENT"),
    ) = idOf(
        mvc
            .post("/api/v1/posts/$postId/comments") {
                header("Authorization", auth)
                contentType = MediaType.APPLICATION_JSON
                content = json("body" to body)
            }.andExpect { status { isCreated() } },
    )

    private fun report(
        kind: String,
        id: String,
        reason: String = "SPAM",
        auth: String = bearer("STUDENT"),
    ) = mvc
        .post("/api/v1/$kind/$id/reports") {
            header("Authorization", auth)
            contentType = MediaType.APPLICATION_JSON
            content = json("reason" to reason)
        }.andExpect { status { isNoContent() } }

    /** A post reported once by each of the given reasons. */
    private fun reportedPost(
        vararg reasons: String,
        title: String = "Post denunciado",
        body: String = "texto do post",
    ): String {
        val id = publish(title = title, body = body)
        reasons.forEach { report("posts", id, it) }
        return id
    }

    private fun caseOf(targetId: String): String =
        jdbc.queryForObject(
            "SELECT id::text FROM report_case WHERE target_id = ? ORDER BY created_at DESC LIMIT 1",
            String::class.java,
            UUID.fromString(targetId),
        )!!

    private fun get(
        query: String = "",
        auth: String = moderator,
    ) = mvc.get("/api/v1/moderation/reports$query") { header("Authorization", auth) }

    private fun body(result: ResultActionsDsl): JsonNode = mapper.readTree(result.andReturn().response.contentAsString)

    /** Every page of a queue, walked by cursor. */
    private fun walk(
        status: String,
        limit: Int = 50,
    ): List<JsonNode> {
        val items = mutableListOf<JsonNode>()
        var cursor: String? = null
        do {
            val page = body(get("?status=$status&limit=$limit" + (cursor?.let { "&cursor=$it" } ?: "")).andExpect { status { isOk() } })
            page["items"].forEach { items.add(it) }
            cursor = page["nextCursor"].takeIf { !it.isNull }?.asString()
        } while (cursor != null)
        return items
    }

    private fun item(
        status: String,
        targetId: String,
    ): JsonNode? = walk(status).firstOrNull { it["targetId"].asString() == targetId }

    private fun resolve(
        caseId: String,
        outcome: String?,
        reason: String? = null,
        auth: String = moderator,
    ) = mvc.post("/api/v1/moderation/reports/$caseId/resolution") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = json("outcome" to outcome, "reason" to reason)
    }

    private fun ResultActionsDsl.isProblem(
        status: Int,
        code: String,
    ) = andExpect {
        status { isEqualTo(status) }
        content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
        jsonPath("$.code") { value(code) }
    }

    private fun postStatus(id: String) =
        mapper
            .readTree(
                mvc
                    .get("/api/v1/posts/$id") {
                        header("Authorization", moderator)
                    }.andReturn()
                    .response.contentAsString,
            )["status"]
            .asString()

    private fun actions(targetId: String) =
        jdbc.queryForObject("SELECT count(*) FROM moderation_action WHERE target_id = ?", Int::class.java, UUID.fromString(targetId))!!

    @Test
    fun `criterion 45 - the preview is the title and the first 200 characters of the body, without author or reporters`() {
        val author = UUID.randomUUID()
        val reporter = UUID.randomUUID()
        val id = publish(bearer("STUDENT", sub = author), "Título do post", "a".repeat(200) + "b".repeat(50))
        report("posts", id, auth = bearer("STUDENT", sub = reporter))
        val preview = item("OPEN", id)!!["preview"].asString()
        assertEquals("Título do post\n" + "a".repeat(200), preview)

        val raw = get("?limit=50").andReturn().response.contentAsString
        assertFalse(author.toString() in raw || reporter.toString() in raw, "the queue leaked the author or a reporter")
    }

    @Test
    fun `criterion 47 - limit bounds and malformed cursors`() {
        get("?limit=0").isProblem(400, "validation_failed")
        get("?limit=51").isProblem(400, "validation_failed")
        get("?limit=50").andExpect { status { isOk() } }
        get("?cursor=not-a-cursor").isProblem(400, "invalid_cursor")
        get("?status=RESOLVED&cursor=bm90LWEtY3Vyc29y").isProblem(400, "invalid_cursor")
        val page = body(get("?limit=1").andExpect { status { isOk() } })
        assertEquals(1, page["items"].size())
        assertNotNull(page["nextCursor"].asString())
    }

    @Test
    fun `criterion 50 - a bad outcome or an ACTIONED without a valid reason is 400 and changes nothing`() {
        val id = reportedPost("SPAM")
        val case = caseOf(id)
        for (bad in listOf(null, "", "REMOVED", "dismissed")) resolve(case, bad).isProblem(400, "validation_failed")
        for (reason in listOf(null, "", "  ab  ", "x".repeat(301))) resolve(case, "ACTIONED", reason).isProblem(400, "validation_failed")
        assertEquals("ACTIVE", postStatus(id))
        assertEquals(0, actions(id))
        assertNotNull(item("OPEN", id))
        resolve(case, "ACTIONED", "x".repeat(300)).andExpect { status { isNoContent() } }
    }

    @Test
    fun `criterion 54 - a student gets 403 forbidden on every queue route and no token is 401`() {
        val id = reportedPost("SPAM")
        val student = bearer("STUDENT")
        get(auth = student).isProblem(403, "forbidden")
        resolve(caseOf(id), "DISMISSED", auth = student).isProblem(403, "forbidden")
        assertNotNull(item("OPEN", id))
        mvc.get("/api/v1/moderation/reports").andExpect { status { isUnauthorized() } }
        mvc
            .post("/api/v1/moderation/reports/${caseOf(id)}/resolution") {
                contentType = MediaType.APPLICATION_JSON
                content = json("outcome" to "DISMISSED")
            }.andExpect { status { isUnauthorized() } }
    }

    @Test
    fun `criterion 54 - an admin reads and resolves too`() {
        val id = reportedPost("SPAM")
        assertNotNull(walk("OPEN").firstOrNull { it["targetId"].asString() == id })
        resolve(caseOf(id), "DISMISSED", auth = admin).andExpect { status { isNoContent() } }
    }

    @Test
    fun `criterion 55 - a banned moderator gets 403 user_banned when resolving`() {
        val id = reportedPost("SPAM")
        val sub = UUID.randomUUID()
        jdbc.update(
            "INSERT INTO user_profile (sub, nickname, created_at, banned_at) VALUES (?, ?, now(), now())",
            sub,
            "banned_${sub.toString().take(8)}",
        )
        resolve(caseOf(id), "DISMISSED", auth = bearer("MODERATOR", sub = sub)).isProblem(403, "user_banned")
        assertNotNull(item("OPEN", id))
    }

    @Test
    fun `ACTIONED answers 204 and stores the reason trimmed`() {
        val id = reportedPost("SPAM")
        resolve(caseOf(id), "ACTIONED", "  ofensivo  ").andExpect { status { isNoContent() } }
        assertEquals(
            "ofensivo",
            jdbc.queryForObject("SELECT reason FROM moderation_action WHERE target_id = ?", String::class.java, UUID.fromString(id)),
        )
        assertEquals("ACTIONED", item("RESOLVED", id)!!["resolution"].asString())
    }

    @Test
    fun `a case is written with its documented fields`() {
        val id = reportedPost("SPAM", "SPAM")

        val case = item("OPEN", id)!!
        assertEquals(caseOf(id), case["id"].asString())
        assertEquals("POST", case["targetType"].asString())
        assertEquals(id, case["targetId"].asString())
        assertEquals("ACTIVE", case["targetStatus"].asString())
        assertEquals("Post denunciado\ntexto do post", case["preview"].asString())
        assertEquals(2, case["reportCount"].asInt())
        assertEquals(2, case["reasons"]["SPAM"].asInt())
        assertTrue(case["firstReportedAt"].asString() <= case["lastReportedAt"].asString())
        assertEquals("OPEN", case["status"].asString())
        assertTrue(case["resolution"].isNull)
        assertTrue(case["resolvedAt"].isNull)
    }
}
