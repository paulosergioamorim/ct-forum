package br.edu.ctforum.integration.moderation

import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.comment.internal.CommentServiceImpl
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.moderation.internal.ModerationService
import br.edu.ctforum.moderation.internal.ReportReason
import br.edu.ctforum.moderation.internal.ReportService
import br.edu.ctforum.profile.internal.ProfileServiceImpl
import br.edu.ctforum.shared.ApiException
import br.edu.ctforum.support.ContentFixture
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.assertRefused
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals

/** `ReportService` (plan phase-2 criteria 36-43). */
@IntegrationTest
@Import(TestJwtConfig::class)
class ReportServiceTest {
    @Autowired
    lateinit var categories: CategoryServiceImpl

    @Autowired
    lateinit var posts: PostServiceImpl

    @Autowired
    lateinit var comments: CommentServiceImpl

    @Autowired
    lateinit var profiles: ProfileServiceImpl

    @Autowired
    lateinit var jdbc: JdbcTemplate

    private val content by lazy { ContentFixture(categories, posts, profiles) }
    private val categoryId by lazy { content.category() }

    private fun publish(
        author: UUID = content.user(),
        title: String = "Post denunciado",
        body: String = "texto do post",
    ) = content.publish(categoryId, title, body, author)

    private fun comment(
        postId: UUID,
        author: UUID = content.user(),
        parent: UUID? = null,
        body: String = "texto do comentário",
    ) = comments.create(postId, author, body, parent, isStaff = false).id

    /** Runs [call] twice at the same moment; each result is "ok" or the status and `code` that refused it. */
    private fun twiceAtOnce(call: (Int) -> Unit): List<String> {
        val barrier = CyclicBarrier(2)
        val pool = Executors.newFixedThreadPool(2)
        try {
            return List(2) { n ->
                pool.submit<String> {
                    barrier.await(10, TimeUnit.SECONDS)
                    try {
                        call(n)
                        "ok"
                    } catch (refused: ApiException) {
                        "${refused.status.value()} ${refused.code}"
                    }
                }
            }.map { it.get(30, TimeUnit.SECONDS) }.sortedByDescending { it == "ok" }
        } finally {
            pool.shutdownNow()
        }
    }

    @Autowired
    lateinit var reportService: ReportService

    @Autowired
    lateinit var moderation: ModerationService

    private fun report(
        postId: UUID,
        reporter: UUID = content.user(),
        reason: ReportReason = ReportReason.SPAM,
    ) = reportService.reportPost(reporter, postId, reason, null)

    private fun openCases(targetId: UUID) =
        jdbc.queryForObject("SELECT count(*) FROM report_case WHERE target_id = ? AND status = 'OPEN'", Int::class.java, targetId)!!

    private fun reports(targetId: UUID) =
        jdbc.queryForObject("SELECT count(*) FROM report WHERE target_id = ?", Int::class.java, targetId)!!

    private fun casesOfReports(targetId: UUID) =
        jdbc.queryForObject("SELECT count(DISTINCT case_id) FROM report WHERE target_id = ?", Int::class.java, targetId)

    private fun dismiss(targetId: UUID) =
        jdbc.update("UPDATE report_case SET status = 'RESOLVED', resolution = 'DISMISSED' WHERE target_id = ?", targetId)

    @Test
    fun `criterion 36 - reports of the same target join one OPEN case`() {
        val postId = publish()
        repeat(3) { report(postId) }
        assertEquals(1, openCases(postId))
        assertEquals(3, reports(postId))
        assertEquals(1, casesOfReports(postId))
    }

    @Test
    fun `criterion 36 - simultaneous first reports of different users leave one OPEN case with both reports`() {
        repeat(5) {
            val postId = publish()
            val reporters = List(2) { content.user() }
            assertEquals(listOf("ok", "ok"), twiceAtOnce { report(postId, reporters[it]) })
            assertEquals(1, openCases(postId))
            assertEquals(2, reports(postId))
            assertEquals(1, casesOfReports(postId))
        }
    }

    @Test
    fun `criterion 37 - the same user reporting again gets 409 and the count does not change`() {
        val postId = publish()
        val me = content.user()
        report(postId, me)
        assertRefused(409, "already_reported") { report(postId, me, ReportReason.OFFENSIVE) }
        assertEquals(1, reports(postId))
        assertEquals(1, openCases(postId))
    }

    @Test
    fun `criterion 37 - a repeated first report leaves no empty case behind after a resolved one`() {
        val postId = publish()
        val me = content.user()
        report(postId, me)
        dismiss(postId)
        assertRefused(409, "already_reported") { report(postId, me) }
        assertEquals(0, openCases(postId))
    }

    @Test
    fun `criterion 38 - reporting your own post or comment is 403 cannot_report_own`() {
        val author = content.user()
        val postId = publish(author)
        val commentId = comment(postId, author)
        assertRefused(403, "cannot_report_own") { report(postId, author) }
        assertRefused(403, "cannot_report_own") { reportService.reportComment(author, commentId, ReportReason.SPAM, null) }
        assertEquals(0, reports(postId) + reports(commentId))
    }

    @Test
    fun `criterion 38 - authorship is checked before the state`() {
        val author = content.user()
        val postId = publish(author)
        posts.delete(postId, author)
        assertRefused(403, "cannot_report_own") { report(postId, author) }
    }

    @Test
    fun `criterion 39 - an unknown target is 404 and deleted or removed content is 409`() {
        val me = content.user()

        fun reportComment(id: UUID) = reportService.reportComment(me, id, ReportReason.SPAM, null)
        assertRefused(404, "post_not_found") { report(UUID.randomUUID(), me) }
        assertRefused(404, "comment_not_found") { reportComment(UUID.randomUUID()) }

        val author = content.user()
        val deleted = publish(author)
        posts.delete(deleted, author)
        assertRefused(409, "content_removed") { report(deleted, me) }

        val removed = comment(publish())
        moderation.removeComment(UUID.randomUUID(), removed, "conteúdo ofensivo")
        assertRefused(409, "content_removed") { reportComment(removed) }
        assertEquals(0, reports(deleted) + reports(removed))
    }

    @Test
    fun `criterion 40 - reporting does not look at the course, even in a restricted category`() {
        // A category of its own, restricted to a course nobody has: only staff can post in it.
        val restricted = content.category()
        val courseId = UUID.randomUUID()
        jdbc.update("INSERT INTO course (id, name) VALUES (?, ?)", courseId, "Curso restrito $courseId")
        jdbc.update("INSERT INTO category_course (category_id, course_id) VALUES (?, ?)", restricted, courseId)
        val postId = posts.create(restricted, content.user(), "Post restrito", "texto do post", isStaff = true).id
        // Two students with no course: a course check on reports would answer 403 course_not_allowed.
        report(postId)
        report(postId)
        assertEquals(2, reports(postId))
    }

    @Test
    fun `criterion 43 - a new user reporting after a resolved case opens a new OPEN case`() {
        val postId = publish()
        report(postId)
        dismiss(postId)
        report(postId)
        assertEquals(1, openCases(postId))
        assertEquals(
            1,
            jdbc.queryForObject(
                "SELECT count(*) FROM report r JOIN report_case c ON c.id = r.case_id WHERE c.target_id = ? AND c.status = 'OPEN'",
                Int::class.java,
                postId,
            ),
        )
        assertEquals(2, reports(postId))
    }
}
