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
import org.springframework.test.web.servlet.post
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals

/** Plan phase-2, slice S5 (criteria 34-43). */
@IntegrationTest
@Import(TestJwtConfig::class)
class ReportTest {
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
                    content = json("name" to "rep$name", "slug" to "rep${name.take(20)}")
                }.andExpect { status { isCreated() } },
        )
    }

    private fun publish(auth: String = bearer("STUDENT")) =
        idOf(
            mvc
                .post("/api/v1/categories/$categoryId/posts") {
                    header("Authorization", auth)
                    contentType = MediaType.APPLICATION_JSON
                    content = json("title" to "Post a denunciar", "body" to "texto do post")
                }.andExpect { status { isCreated() } },
        )

    private fun comment(
        postId: String,
        auth: String = bearer("STUDENT"),
    ) = idOf(
        mvc
            .post("/api/v1/posts/$postId/comments") {
                header("Authorization", auth)
                contentType = MediaType.APPLICATION_JSON
                content = json("body" to "texto do comentário")
            }.andExpect { status { isCreated() } },
    )

    private fun report(
        kind: String,
        id: Any,
        auth: String = bearer("STUDENT"),
        vararg fields: Pair<String, Any?>,
    ) = mvc.post("/api/v1/$kind/$id/reports") {
        header("Authorization", auth)
        contentType = MediaType.APPLICATION_JSON
        content = if (fields.isEmpty()) json("reason" to "SPAM") else json(*fields)
    }

    private fun ResultActionsDsl.isProblem(
        status: Int,
        code: String,
    ) = andExpect {
        status { isEqualTo(status) }
        content { contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON) }
        jsonPath("$.code") { value(code) }
    }

    private fun openCases(targetId: String) =
        jdbc.queryForObject(
            "SELECT count(*) FROM report_case WHERE target_id = ? AND status = 'OPEN'",
            Int::class.java,
            UUID.fromString(targetId),
        )!!

    private fun reports(targetId: String) =
        jdbc.queryForObject("SELECT count(*) FROM report WHERE target_id = ?", Int::class.java, UUID.fromString(targetId))!!

    // --- criteria 34 and 35

    @Test
    fun `criterion 34 - a post and a comment are reported with each reason, details optional up to 300`() {
        val postId = publish()
        val commentId = comment(postId)
        for ((reason, kind, id) in listOf(
            Triple("SPAM", "posts", postId),
            Triple("OFFENSIVE", "comments", commentId),
        )) {
            report(kind, id, bearer("STUDENT"), "reason" to reason).andExpect { status { isNoContent() } }
        }
        report("posts", postId, bearer("STUDENT"), "reason" to "OFF_TOPIC", "details" to "x".repeat(300))
            .andExpect { status { isNoContent() } }
        report("posts", postId, bearer("STUDENT"), "reason" to "OTHER", "details" to "  detalhe  ")
            .andExpect { status { isNoContent() } }
        assertEquals(3, reports(postId))
        assertEquals(
            "detalhe",
            jdbc.queryForObject(
                "SELECT details FROM report WHERE target_id = ? AND reason = 'OTHER'",
                String::class.java,
                UUID.fromString(postId),
            ),
        )
    }

    @Test
    fun `criterion 34 - details of 301 characters is 400 and registers nothing`() {
        val postId = publish()
        report("posts", postId, bearer("STUDENT"), "reason" to "SPAM", "details" to "x".repeat(301)).isProblem(400, "validation_failed")
        assertEquals(0, reports(postId))
    }

    @Test
    fun `criterion 35 - a missing or unknown reason is 400`() {
        val postId = publish()
        report("posts", postId, bearer("STUDENT"), "details" to "sem motivo").isProblem(400, "validation_failed")
        report("posts", postId, bearer("STUDENT"), "reason" to "BORING").isProblem(400, "validation_failed")
        report("posts", postId, bearer("STUDENT"), "reason" to null).isProblem(400, "validation_failed")
        assertEquals(0, reports(postId))
    }

    // --- criterion 36

    @Test
    fun `criterion 36 - reports of the same target join one OPEN case`() {
        val postId = publish()
        repeat(3) { report("posts", postId).andExpect { status { isNoContent() } } }
        assertEquals(1, openCases(postId))
        assertEquals(3, reports(postId))
        assertEquals(
            1,
            jdbc.queryForObject("SELECT count(DISTINCT case_id) FROM report WHERE target_id = ?", Int::class.java, UUID.fromString(postId)),
        )
    }

    @Test
    fun `criterion 36 - simultaneous first reports of different users leave one OPEN case with both reports`() {
        repeat(5) {
            val postId = publish()
            val barrier = CyclicBarrier(2)
            val pool = Executors.newFixedThreadPool(2)
            try {
                val statuses =
                    List(2) {
                        pool.submit<Int> {
                            barrier.await(10, TimeUnit.SECONDS)
                            report("posts", postId).andReturn().response.status
                        }
                    }.map { it.get(30, TimeUnit.SECONDS) }
                assertEquals(listOf(204, 204), statuses)
            } finally {
                pool.shutdownNow()
            }
            assertEquals(1, openCases(postId))
            assertEquals(2, reports(postId))
            assertEquals(
                1,
                jdbc.queryForObject(
                    "SELECT count(DISTINCT case_id) FROM report WHERE target_id = ?",
                    Int::class.java,
                    UUID.fromString(postId),
                ),
            )
        }
    }

    // --- criterion 37

    @Test
    fun `criterion 37 - the same user reporting again gets 409 and the count does not change`() {
        val postId = publish()
        val me = bearer("STUDENT")
        report("posts", postId, me).andExpect { status { isNoContent() } }
        report("posts", postId, me, "reason" to "OFFENSIVE").isProblem(409, "already_reported")
        assertEquals(1, reports(postId))
        assertEquals(1, openCases(postId))
    }

    @Test
    fun `criterion 37 - a repeated first report leaves no empty case behind after a resolved one`() {
        val postId = publish()
        val me = bearer("STUDENT")
        report("posts", postId, me).andExpect { status { isNoContent() } }
        jdbc.update("UPDATE report_case SET status = 'RESOLVED', resolution = 'DISMISSED' WHERE target_id = ?", UUID.fromString(postId))
        report("posts", postId, me).isProblem(409, "already_reported")
        assertEquals(0, openCases(postId))
    }

    // --- criteria 38 and 39

    @Test
    fun `criterion 38 - reporting your own post or comment is 403 cannot_report_own`() {
        val author = UUID.randomUUID()
        val authorToken = bearer("STUDENT", sub = author)
        val postId = publish(authorToken)
        val commentId = comment(postId, authorToken)
        report("posts", postId, authorToken).isProblem(403, "cannot_report_own")
        report("comments", commentId, authorToken).isProblem(403, "cannot_report_own")
        assertEquals(0, reports(postId) + reports(commentId))
    }

    @Test
    fun `criterion 39 - an unknown target is 404 and deleted or removed content is 409`() {
        report("posts", UUID.randomUUID()).isProblem(404, "post_not_found")
        report("comments", UUID.randomUUID()).isProblem(404, "comment_not_found")

        val author = bearer("STUDENT")
        val deleted = publish(author)
        mvc.delete("/api/v1/posts/$deleted") { header("Authorization", author) }.andExpect { status { isNoContent() } }
        report("posts", deleted).isProblem(409, "content_removed")

        val removedComment = comment(publish())
        mvc
            .post("/api/v1/moderation/comments/$removedComment/removal") {
                header("Authorization", moderator)
                contentType = MediaType.APPLICATION_JSON
                content = json("reason" to "conteúdo ofensivo")
            }.andExpect { status { isNoContent() } }
        report("comments", removedComment).isProblem(409, "content_removed")
        assertEquals(0, reports(deleted) + reports(removedComment))
    }

    // --- criterion 40

    @Test
    fun `criterion 40 - reporting does not look at the course, even in a restricted category`() {
        // A category of its own, restricted to a course nobody has: only staff can post in it.
        val restricted = createCategory()
        val courseId = UUID.randomUUID()
        jdbc.update("INSERT INTO course (id, name) VALUES (?, ?)", courseId, "Curso restrito $courseId")
        jdbc.update("INSERT INTO category_course (category_id, course_id) VALUES (?, ?)", UUID.fromString(restricted), courseId)
        val postId =
            idOf(
                mvc
                    .post("/api/v1/categories/$restricted/posts") {
                        header("Authorization", moderator)
                        contentType = MediaType.APPLICATION_JSON
                        content = json("title" to "Post restrito", "body" to "texto do post")
                    }.andExpect { status { isCreated() } },
            )
        // Two students with no course: a course check on reports would answer 403 course_not_allowed.
        report("posts", postId, bearer("STUDENT")).andExpect { status { isNoContent() } }
        report("posts", postId, bearer("STUDENT")).andExpect { status { isNoContent() } }
        assertEquals(2, reports(postId))
    }

    // --- criteria 41 and 42

    @Test
    fun `criterion 41 - a banned user gets 403 user_banned before any other check`() {
        val sub = UUID.randomUUID()
        val token = bearer("STUDENT", sub = sub)
        report("posts", publish(), token).andExpect { status { isNoContent() } }
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", sub)
        report("posts", UUID.randomUUID(), token, "reason" to "bad").isProblem(403, "user_banned")
        report("comments", publish(), token).isProblem(403, "user_banned")
    }

    @Test
    fun `criterion 42 - no token is 401`() {
        mvc
            .post("/api/v1/posts/${UUID.randomUUID()}/reports") {
                contentType = MediaType.APPLICATION_JSON
                content = json("reason" to "SPAM")
            }.andExpect { status { isUnauthorized() } }
    }

    // --- criterion 43

    @Test
    fun `criterion 43 - a new user reporting after a resolved case opens a new OPEN case`() {
        val postId = publish()
        report("posts", postId).andExpect { status { isNoContent() } }
        jdbc.update("UPDATE report_case SET status = 'RESOLVED', resolution = 'DISMISSED' WHERE target_id = ?", UUID.fromString(postId))
        report("posts", postId).andExpect { status { isNoContent() } }
        assertEquals(1, openCases(postId))
        assertEquals(
            1,
            jdbc.queryForObject(
                "SELECT count(*) FROM report r JOIN report_case c ON c.id = r.case_id WHERE c.target_id = ? AND c.status = 'OPEN'",
                Int::class.java,
                UUID.fromString(postId),
            ),
        )
        assertEquals(2, reports(postId))
    }
}
