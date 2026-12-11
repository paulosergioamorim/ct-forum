package br.edu.ctforum.integration.moderation

import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.comment.internal.CommentServiceImpl
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.moderation.internal.CaseStatus
import br.edu.ctforum.moderation.internal.ModerationService
import br.edu.ctforum.moderation.internal.ReportCaseResponse
import br.edu.ctforum.moderation.internal.ReportOutcome
import br.edu.ctforum.moderation.internal.ReportQueueService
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
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `ReportQueueService.resolve` (plan phase-2 criteria 48-53). */
@IntegrationTest
@Import(TestJwtConfig::class)
class ReportQueueServiceResolutionTest {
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
    lateinit var queue: ReportQueueService

    @Autowired
    lateinit var moderation: ModerationService

    private fun report(
        postId: UUID,
        reason: String = "SPAM",
    ) = reportService.reportPost(content.user(), postId, ReportReason.valueOf(reason), null)

    @Test
    fun `an ACTIONED resolution whose action cannot be recorded removes nothing and leaves the case open`() {
        val postId = reportedPost("SPAM")
        val caseId = caseOf(postId)
        val actor = UUID.randomUUID()
        jdbc.execute(
            """
            CREATE OR REPLACE FUNCTION refuse_action() RETURNS TRIGGER LANGUAGE plpgsql AS
            $$ BEGIN IF NEW.actor_sub = '$actor' THEN RAISE EXCEPTION 'refused for the test'; END IF; RETURN NEW; END $$
            """,
        )
        jdbc.execute("CREATE TRIGGER refuse_action BEFORE INSERT ON moderation_action FOR EACH ROW EXECUTE FUNCTION refuse_action()")
        try {
            assertFailsWith<Exception> { queue.resolve(actor, caseId, ReportOutcome.ACTIONED, "conteúdo ofensivo") }
        } finally {
            jdbc.execute("DROP TRIGGER refuse_action ON moderation_action")
        }

        assertEquals("ACTIVE", jdbc.queryForObject("SELECT status FROM post WHERE id = ?", String::class.java, postId))
        assertEquals("OPEN", jdbc.queryForObject("SELECT status FROM report_case WHERE id = ?", String::class.java, caseId))
    }

    private fun reportComment(commentId: UUID) = reportService.reportComment(content.user(), commentId, ReportReason.SPAM, null)

    /** A post reported once by each of the given reasons. */
    private fun reportedPost(vararg reasons: String): UUID = publish().also { id -> reasons.forEach { report(id, it) } }

    private fun caseOf(targetId: UUID): UUID =
        jdbc.queryForObject(
            "SELECT id FROM report_case WHERE target_id = ? ORDER BY created_at DESC LIMIT 1",
            UUID::class.java,
            targetId,
        )!!

    /** Every page of a queue, walked by cursor. */
    private fun walk(
        status: String,
        limit: Int = 50,
    ): List<ReportCaseResponse> {
        val items = mutableListOf<ReportCaseResponse>()
        var cursor: String? = null
        do {
            val page = queue.list(CaseStatus.parse(status), cursor, limit)
            items.addAll(page.items)
            cursor = page.nextCursor
        } while (cursor != null)
        return items
    }

    private fun item(
        status: String,
        targetId: UUID,
    ) = walk(status).firstOrNull { it.targetId == targetId }

    private fun resolve(
        caseId: UUID,
        outcome: ReportOutcome,
        reason: String? = null,
        actor: UUID = UUID.randomUUID(),
    ) = queue.resolve(actor, caseId, outcome, reason)

    private fun actions(targetId: UUID) =
        jdbc.queryForObject("SELECT count(*) FROM moderation_action WHERE target_id = ?", Int::class.java, targetId)!!

    private fun postStatus(id: UUID) = posts.get(id, content.user()).status.name

    @Test
    fun `criterion 48 - DISMISSED closes the case, leaves the content alone and ignores the reason`() {
        val id = reportedPost("SPAM")
        resolve(caseOf(id), ReportOutcome.DISMISSED, "x")
        assertEquals("ACTIVE", postStatus(id))
        assertEquals(0, actions(id))
        val row = jdbc.queryForMap("SELECT status, resolution, resolved_by, resolved_at FROM report_case WHERE target_id = ?", id)
        assertEquals("RESOLVED", row["status"])
        assertEquals("DISMISSED", row["resolution"])
        assertNotNull(row["resolved_by"])
        assertNotNull(row["resolved_at"])
    }

    @Test
    fun `criterion 49 - ACTIONED removes a post and a comment, records the action with the reason and closes the case`() {
        val postId = reportedPost("OFFENSIVE")
        val commentId = comment(publish())
        reportComment(commentId)
        resolve(caseOf(postId), ReportOutcome.ACTIONED, "ofensivo")
        resolve(caseOf(commentId), ReportOutcome.ACTIONED, "spam óbvio")

        assertEquals("REMOVED_BY_MODERATOR", postStatus(postId))
        assertEquals("REMOVED_BY_MODERATOR", jdbc.queryForObject("SELECT status FROM comment WHERE id = ?", String::class.java, commentId))
        val post = jdbc.queryForMap("SELECT action, target_type, reason FROM moderation_action WHERE target_id = ?", postId)
        assertEquals(mapOf("action" to "REMOVE_POST", "target_type" to "POST", "reason" to "ofensivo"), post)
        assertEquals(
            "REMOVE_COMMENT",
            jdbc.queryForObject("SELECT action FROM moderation_action WHERE target_id = ?", String::class.java, commentId),
        )
        assertEquals(ReportOutcome.ACTIONED, item("RESOLVED", postId)!!.resolution)
        assertEquals(ContentStatus.REMOVED_BY_MODERATOR, item("RESOLVED", postId)!!.targetStatus)
    }

    @Test
    fun `criterion 50 - the service refuses ACTIONED without a valid reason and changes nothing`() {
        val id = reportedPost("SPAM")
        val case = caseOf(id)
        for (bad in listOf(null, "", "ab", "x".repeat(301))) {
            assertRefused(400, "validation_failed") { resolve(case, ReportOutcome.ACTIONED, bad) }
        }
        assertEquals("ACTIVE", postStatus(id))
        assertEquals(0, actions(id))
        assertNotNull(item("OPEN", id))
    }

    @Test
    fun `criterion 51 - resolving a resolved case is 409 and records nothing more`() {
        val id = reportedPost("SPAM")
        val case = caseOf(id)
        resolve(case, ReportOutcome.ACTIONED, "removido")
        assertRefused(409, "report_already_resolved") { resolve(case, ReportOutcome.ACTIONED, "removido de novo") }
        assertRefused(409, "report_already_resolved") { resolve(case, ReportOutcome.DISMISSED) }
        assertEquals(1, actions(id))
    }

    @Test
    fun `criterion 51 - two simultaneous resolutions are accepted once and record one action`() {
        repeat(5) {
            val id = reportedPost("SPAM")
            val case = caseOf(id)
            val results = twiceAtOnce { resolve(case, ReportOutcome.ACTIONED, "removido $it") }
            assertEquals("ok", results[0])
            assertTrue(results[1].startsWith("409 "), "the second resolution was not a conflict: ${results[1]}")
            assertEquals(1, actions(id))
        }
    }

    @Test
    fun `criterion 51 - two simultaneous dismissals are accepted once`() {
        repeat(5) {
            val case = caseOf(reportedPost("SPAM"))
            // Dismissing touches no content, so only the case-level guard can refuse the second one.
            assertEquals(listOf("ok", "409 report_already_resolved"), twiceAtOnce { resolve(case, ReportOutcome.DISMISSED) })
        }
    }

    @Test
    fun `criterion 52 - an unknown case is 404 report_not_found`() {
        assertRefused(404, "report_not_found") { resolve(UUID.randomUUID(), ReportOutcome.DISMISSED) }
    }

    @Test
    fun `criterion 53 - ACTIONED on a target that is no longer active is 409 and the case stays open, DISMISSED still works`() {
        val author = content.user()
        val id = publish(author)
        report(id)
        posts.delete(id, author)
        val case = caseOf(id)

        assertRefused(409, "content_removed") { resolve(case, ReportOutcome.ACTIONED, "removido") }
        assertEquals(0, actions(id))
        assertNotNull(item("OPEN", id))

        resolve(case, ReportOutcome.DISMISSED)
        assertNull(item("OPEN", id))
    }
}
