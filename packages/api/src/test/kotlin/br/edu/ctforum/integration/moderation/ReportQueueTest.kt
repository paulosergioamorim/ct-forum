package br.edu.ctforum.integration.moderation

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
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
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Plan phase-2, slice S6 (criteria 44-56). The database is shared with other tests, so cases are found by target id. */
@IntegrationTest
@Import(TestJwtConfig::class)
class ReportQueueTest {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    @Autowired
    lateinit var entityManagerFactory: jakarta.persistence.EntityManagerFactory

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

    // --- criterion 44

    @Test
    fun `criterion 44 - open cases come one per target, most reported first, with reasons and dates`() {
        val three = reportedPost("SPAM", "SPAM", "OFFENSIVE")
        val two = reportedPost("OTHER", "OFF_TOPIC")
        val one = reportedPost("SPAM")
        val ids = walk("OPEN").map { it["targetId"].asString() }

        assertEquals(1, ids.count { it == three })
        assertTrue(ids.indexOf(three) < ids.indexOf(two), "3 reports before 2")
        assertTrue(ids.indexOf(two) < ids.indexOf(one), "2 reports before 1")
        val first = item("OPEN", three)!!
        assertEquals(3, first["reportCount"].asInt())
        assertEquals(2, first["reasons"]["SPAM"].asInt())
        assertEquals(1, first["reasons"]["OFFENSIVE"].asInt())
        assertEquals("POST", first["targetType"].asString())
        assertEquals("ACTIVE", first["targetStatus"].asString())
        assertEquals("OPEN", first["status"].asString())
        assertEquals(caseOf(three), first["id"].asString())
        assertTrue(first["firstReportedAt"].asString() <= first["lastReportedAt"].asString())
        assertTrue(first["resolution"].isNull)
    }

    @Test
    fun `criterion 44 - a tie in the count is broken by id descending`() {
        val older = reportedPost("SPAM", "OTHER")
        val newer = reportedPost("SPAM", "OTHER")
        val ids = walk("OPEN").map { it["targetId"].asString() }
        assertTrue(ids.indexOf(newer) < ids.indexOf(older), "same count: the larger id comes first")
    }

    @Test
    fun `criterion 44 - a comment is a case of its own kind`() {
        val postId = publish()
        val commentId = comment(postId)
        report("comments", commentId)
        val case = item("OPEN", commentId)!!
        assertEquals("COMMENT", case["targetType"].asString())
        assertEquals("texto do comentário", case["preview"].asString())
    }

    // --- criterion 45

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
    fun `criterion 45 - the preview is null once the target is deleted or removed`() {
        val author = bearer("STUDENT")
        val deleted = publish(author)
        report("posts", deleted)
        mvc.delete("/api/v1/posts/$deleted") { header("Authorization", author) }.andExpect { status { isNoContent() } }
        val removed = reportedPost("SPAM")
        mvc
            .post("/api/v1/moderation/posts/$removed/removal") {
                header("Authorization", moderator)
                contentType = MediaType.APPLICATION_JSON
                content = json("reason" to "conteúdo ofensivo")
            }.andExpect { status { isNoContent() } }

        for ((id, status) in listOf(deleted to "DELETED_BY_AUTHOR", removed to "REMOVED_BY_MODERATOR")) {
            val case = item("OPEN", id)!!
            assertEquals(status, case["targetStatus"].asString())
            assertTrue(case["preview"].isNull)
        }
    }

    // --- criterion 46

    @Test
    fun `criterion 46 - resolved cases come newest first with resolution and resolvedAt, and are not open`() {
        val first = reportedPost("SPAM")
        val second = reportedPost("SPAM")
        resolve(caseOf(first), "DISMISSED").andExpect { status { isNoContent() } }
        resolve(caseOf(second), "ACTIONED", "removido").andExpect { status { isNoContent() } }

        val resolved = walk("RESOLVED").map { it["targetId"].asString() }
        assertTrue(resolved.indexOf(second) < resolved.indexOf(first), "newest resolution first")
        assertEquals(null, item("OPEN", first))
        assertEquals(null, item("OPEN", second))
        val dismissed = item("RESOLVED", first)!!
        assertEquals("DISMISSED", dismissed["resolution"].asString())
        assertEquals("RESOLVED", dismissed["status"].asString())
        assertNotNull(dismissed["resolvedAt"].asString())
        assertEquals("ACTIONED", item("RESOLVED", second)!!["resolution"].asString())
    }

    @Test
    fun `criterion 46 - an unknown status is 400`() {
        get("?status=ALL").isProblem(400, "validation_failed")
        get("?status=").isProblem(400, "validation_failed")
    }

    // --- criterion 47

    @Test
    fun `criterion 47 - pages continue by cursor without repeating or skipping`() {
        val mine = List(5) { reportedPost("SPAM", "OTHER") }
        val everything = walk("OPEN", limit = 50).map { it["id"].asString() }
        val paged = walk("OPEN", limit = 2).map { it["id"].asString() }
        assertEquals(everything, paged)
        assertEquals(paged.size, paged.toSet().size)
        assertTrue(mine.all { caseOf(it) in paged })
    }

    @Test
    fun `criterion 47 - resolved pages continue by cursor too`() {
        repeat(5) { resolve(caseOf(reportedPost("SPAM")), "DISMISSED").andExpect { status { isNoContent() } } }
        val all = walk("RESOLVED", limit = 50).map { it["id"].asString() }
        val paged = walk("RESOLVED", limit = 2).map { it["id"].asString() }
        assertEquals(all, paged)
        assertEquals(paged.size, paged.toSet().size)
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

    // --- criteria 48-50

    @Test
    fun `criterion 48 - DISMISSED closes the case, leaves the content alone and ignores the reason`() {
        val id = reportedPost("SPAM")
        resolve(caseOf(id), "DISMISSED", "x").andExpect { status { isNoContent() } }
        assertEquals("ACTIVE", postStatus(id))
        assertEquals(0, actions(id))
        val row =
            jdbc.queryForMap(
                "SELECT status, resolution, resolved_by, resolved_at FROM report_case WHERE target_id = ?",
                UUID.fromString(id),
            )
        assertEquals("RESOLVED", row["status"])
        assertEquals("DISMISSED", row["resolution"])
        assertNotNull(row["resolved_by"])
        assertNotNull(row["resolved_at"])
    }

    @Test
    fun `criterion 49 - ACTIONED removes a post and a comment, records the action with the reason and closes the case`() {
        val postId = reportedPost("OFFENSIVE")
        val commentId = comment(publish())
        report("comments", commentId)
        resolve(caseOf(postId), "ACTIONED", "  ofensivo  ").andExpect { status { isNoContent() } }
        resolve(caseOf(commentId), "ACTIONED", "spam óbvio").andExpect { status { isNoContent() } }

        assertEquals("REMOVED_BY_MODERATOR", postStatus(postId))
        assertEquals(
            "REMOVED_BY_MODERATOR",
            jdbc.queryForObject("SELECT status FROM comment WHERE id = ?", String::class.java, UUID.fromString(commentId)),
        )
        val post =
            jdbc.queryForMap(
                "SELECT action, target_type, reason FROM moderation_action WHERE target_id = ?",
                UUID.fromString(postId),
            )
        assertEquals(mapOf("action" to "REMOVE_POST", "target_type" to "POST", "reason" to "ofensivo"), post)
        assertEquals(
            "REMOVE_COMMENT",
            jdbc.queryForObject("SELECT action FROM moderation_action WHERE target_id = ?", String::class.java, UUID.fromString(commentId)),
        )
        assertEquals("ACTIONED", item("RESOLVED", postId)!!["resolution"].asString())
        assertEquals("REMOVED_BY_MODERATOR", item("RESOLVED", postId)!!["targetStatus"].asString())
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

    // --- criteria 51 and 52

    @Test
    fun `criterion 51 - resolving a resolved case is 409 and records nothing more`() {
        val id = reportedPost("SPAM")
        val case = caseOf(id)
        resolve(case, "ACTIONED", "removido").andExpect { status { isNoContent() } }
        resolve(case, "ACTIONED", "removido de novo").isProblem(409, "report_already_resolved")
        resolve(case, "DISMISSED").isProblem(409, "report_already_resolved")
        assertEquals(1, actions(id))
    }

    @Test
    fun `criterion 51 - two simultaneous resolutions are accepted once and record one action`() {
        repeat(5) {
            val id = reportedPost("SPAM")
            val case = caseOf(id)
            val barrier = CyclicBarrier(2)
            val pool = Executors.newFixedThreadPool(2)
            try {
                val statuses =
                    List(2) { n ->
                        pool.submit<Int> {
                            barrier.await(10, TimeUnit.SECONDS)
                            resolve(case, "ACTIONED", "removido $n", auth = if (n == 0) moderator else admin).andReturn().response.status
                        }
                    }.map { it.get(30, TimeUnit.SECONDS) }
                assertEquals(listOf(204, 409), statuses.sorted())
            } finally {
                pool.shutdownNow()
            }
            assertEquals(1, actions(id))
        }
    }

    @Test
    fun `criterion 51 - two simultaneous dismissals are accepted once`() {
        repeat(5) {
            val id = reportedPost("SPAM")
            val case = caseOf(id)
            val barrier = CyclicBarrier(2)
            val pool = Executors.newFixedThreadPool(2)
            try {
                val statuses =
                    List(2) { n ->
                        pool.submit<Int> {
                            barrier.await(10, TimeUnit.SECONDS)
                            resolve(case, "DISMISSED", auth = if (n == 0) moderator else admin).andReturn().response.status
                        }
                    }.map { it.get(30, TimeUnit.SECONDS) }
                // Dismissing touches no content, so only the case-level guard can refuse the second one.
                assertEquals(listOf(204, 409), statuses.sorted())
            } finally {
                pool.shutdownNow()
            }
        }
    }

    @Test
    fun `criterion 52 - an unknown case is 404 report_not_found`() {
        resolve(UUID.randomUUID().toString(), "DISMISSED").isProblem(404, "report_not_found")
    }

    // --- criterion 53

    @Test
    fun `criterion 53 - ACTIONED on a target that is no longer active is 409 and the case stays open, DISMISSED still works`() {
        val author = bearer("STUDENT")
        val id = publish(author)
        report("posts", id)
        mvc.delete("/api/v1/posts/$id") { header("Authorization", author) }.andExpect { status { isNoContent() } }
        val case = caseOf(id)

        resolve(case, "ACTIONED", "removido").isProblem(409, "content_removed")
        assertEquals(0, actions(id))
        assertNotNull(item("OPEN", id))

        resolve(case, "DISMISSED").andExpect { status { isNoContent() } }
        assertNull(item("OPEN", id))
    }

    // --- criteria 54 and 55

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

    // --- criterion 56

    @Test
    fun `criterion 56 - a page of 20 cases costs the same statements as a page of 2`() {
        // Four reports each, more than any other test makes, so these cases lead the queue; posts and comments alternate.
        repeat(10) {
            val post = publish()
            val comment = comment(publish())
            repeat(4) { report("posts", post) }
            repeat(4) { report("comments", comment) }
        }
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true

        stats.clear()
        val small = body(get("?limit=2").andExpect { status { isOk() } })
        val twoCases = stats.prepareStatementCount
        stats.clear()
        val large = body(get("?limit=20").andExpect { status { isOk() } })
        val twentyCases = stats.prepareStatementCount

        assertEquals(
            setOf("POST", "COMMENT"),
            small["items"]
                .iterator()
                .asSequence()
                .map { it["targetType"].asString() }
                .toSet(),
        )
        assertEquals(20, large["items"].size())
        assertEquals(
            setOf("POST", "COMMENT"),
            large["items"]
                .iterator()
                .asSequence()
                .map { it["targetType"].asString() }
                .toSet(),
        )
        // page + reasons (one batch) + posts (one batch) + comments (one batch)
        assertEquals(4, twoCases)
        assertEquals(twoCases, twentyCases)
    }
}
