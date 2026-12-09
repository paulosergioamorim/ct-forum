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
import jakarta.persistence.EntityManagerFactory
import org.hibernate.SessionFactory
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import java.util.Base64
import java.util.UUID
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `ReportQueueService.list` (plan phase-2 criteria 44-47 and 56). The database is shared, so cases are found by target id. */
@IntegrationTest
@Import(TestJwtConfig::class)
class ReportQueueServiceTest {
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

    @Autowired
    lateinit var entityManagerFactory: EntityManagerFactory

    @Test
    fun `criterion 44 - open cases come one per target, most reported first, with reasons and dates`() {
        val three = reportedPost("SPAM", "SPAM", "OFFENSIVE")
        val two = reportedPost("OTHER", "OFF_TOPIC")
        val one = reportedPost("SPAM")
        val ids = walk("OPEN").map { it.targetId }

        assertEquals(1, ids.count { it == three })
        assertTrue(ids.indexOf(three) < ids.indexOf(two), "3 reports before 2")
        assertTrue(ids.indexOf(two) < ids.indexOf(one), "2 reports before 1")
        val first = item("OPEN", three)!!
        assertEquals(3, first.reportCount)
        assertEquals(2, first.reasons[ReportReason.SPAM])
        assertEquals(1, first.reasons[ReportReason.OFFENSIVE])
        assertEquals("POST", first.targetType.name)
        assertEquals(ContentStatus.ACTIVE, first.targetStatus)
        assertEquals("OPEN", first.status.name)
        assertEquals(caseOf(three), first.id)
        assertTrue(first.firstReportedAt <= first.lastReportedAt)
        assertNull(first.resolution)
    }

    @Test
    fun `criterion 44 - a tie in the count is broken by id descending`() {
        val older = reportedPost("SPAM", "OTHER")
        val newer = reportedPost("SPAM", "OTHER")
        val ids = walk("OPEN").map { it.targetId }
        assertTrue(ids.indexOf(newer) < ids.indexOf(older), "same count: the larger id comes first")
    }

    @Test
    fun `criterion 44 - a comment is a case of its own kind`() {
        val commentId = comment(publish())
        reportComment(commentId)
        val case = item("OPEN", commentId)!!
        assertEquals("COMMENT", case.targetType.name)
        assertEquals("texto do comentário", case.preview)
    }

    @Test
    fun `web-moderation criterion 1 - a case carries the post a reader opens, open or resolved`() {
        val reportedPost = reportedPost("SPAM")
        val postOfComment = publish()
        val commentId = comment(postOfComment)
        reportComment(commentId)

        assertEquals(reportedPost, item("OPEN", reportedPost)!!.postId)
        assertEquals(postOfComment, item("OPEN", commentId)!!.postId)

        resolve(caseOf(commentId), ReportOutcome.ACTIONED, "conteúdo ofensivo")
        assertEquals(postOfComment, item("RESOLVED", commentId)!!.postId, "removed by the moderation: postId stays")
        resolve(caseOf(reportedPost), ReportOutcome.DISMISSED)
        assertEquals(reportedPost, item("RESOLVED", reportedPost)!!.postId)
    }

    @Test
    fun `criterion 45 - the preview is null once the target is deleted or removed`() {
        val author = content.user()
        val deleted = publish(author)
        report(deleted)
        posts.delete(deleted, author)
        val removed = reportedPost("SPAM")
        moderation.removePost(UUID.randomUUID(), removed, "conteúdo ofensivo")

        for ((id, status) in listOf(deleted to ContentStatus.DELETED_BY_AUTHOR, removed to ContentStatus.REMOVED_BY_MODERATOR)) {
            val case = item("OPEN", id)!!
            assertEquals(status, case.targetStatus)
            assertNull(case.preview)
        }
    }

    @Test
    fun `criterion 46 - resolved cases come newest first with resolution and resolvedAt, and are not open`() {
        val first = reportedPost("SPAM")
        val second = reportedPost("SPAM")
        resolve(caseOf(first), ReportOutcome.DISMISSED)
        resolve(caseOf(second), ReportOutcome.ACTIONED, "removido")

        val resolved = walk("RESOLVED").map { it.targetId }
        assertTrue(resolved.indexOf(second) < resolved.indexOf(first), "newest resolution first")
        assertNull(item("OPEN", first))
        assertNull(item("OPEN", second))
        val dismissed = item("RESOLVED", first)!!
        assertEquals(ReportOutcome.DISMISSED, dismissed.resolution)
        assertEquals("RESOLVED", dismissed.status.name)
        assertNotNull(dismissed.resolvedAt)
        assertEquals(ReportOutcome.ACTIONED, item("RESOLVED", second)!!.resolution)
    }

    @Test
    fun `criterion 46 - an unknown status is 400`() {
        for (bad in listOf("ALL", "")) assertRefused(400, "validation_failed") { CaseStatus.parse(bad) }
    }

    @Test
    fun `criterion 47 - pages continue by cursor without repeating or skipping`() {
        val mine = List(5) { reportedPost("SPAM", "OTHER") }
        val everything = walk("OPEN", limit = 50).map { it.id }
        val paged = walk("OPEN", limit = 2).map { it.id }
        assertEquals(everything, paged)
        assertEquals(paged.size, paged.toSet().size)
        assertTrue(mine.all { caseOf(it) in paged })
    }

    @Test
    fun `criterion 47 - resolved pages continue by cursor too`() {
        repeat(5) { resolve(caseOf(reportedPost("SPAM")), ReportOutcome.DISMISSED) }
        val all = walk("RESOLVED", limit = 50).map { it.id }
        val paged = walk("RESOLVED", limit = 2).map { it.id }
        assertEquals(all, paged)
        assertEquals(paged.size, paged.toSet().size)
    }

    /** Every page of a queue read two cases at a time, in order. */
    private fun pagesOfTwo(status: String): List<List<UUID>> {
        val pages = mutableListOf<List<UUID>>()
        var cursor: String? = null
        do {
            val page = queue.list(CaseStatus.parse(status), cursor, 2)
            pages += page.items.map { it.id }
            cursor = page.nextCursor
        } while (cursor != null)
        return pages
    }

    @Test
    fun `criterion 47 - a page that ends exactly on the last open case has no next cursor`() {
        repeat(2) { reportedPost("SPAM") }
        if (walk("OPEN").size % 2 == 1) reportedPost("SPAM")
        val pages = pagesOfTwo("OPEN")
        assertTrue(pages.dropLast(1).all { it.size == 2 }, "every page but the last is full")
        assertEquals(2, pages.last().size, "an even total ends on a full page, and the walk still stops there")
    }

    @Test
    fun `criterion 47 - a page that ends exactly on the last resolved case has no next cursor`() {
        repeat(2) { resolve(caseOf(reportedPost("SPAM")), ReportOutcome.DISMISSED) }
        if (walk("RESOLVED").size % 2 == 1) resolve(caseOf(reportedPost("SPAM")), ReportOutcome.DISMISSED)
        val pages = pagesOfTwo("RESOLVED")
        assertTrue(pages.dropLast(1).all { it.size == 2 }, "every page but the last is full")
        assertEquals(2, pages.last().size, "an even total ends on a full page, and the walk still stops there")
    }

    @Test
    fun `criterion 47 - the service refuses a limit outside 1 to 50 and a malformed cursor`() {
        for (bad in listOf(0, 51)) assertRefused(400, "validation_failed") { queue.list(CaseStatus.OPEN, null, bad) }
        assertRefused(400, "invalid_cursor") { queue.list(CaseStatus.OPEN, "not-a-cursor", null) }
        assertRefused(400, "invalid_cursor") { queue.list(CaseStatus.RESOLVED, "bm90LWEtY3Vyc29y", null) }
    }

    @Test
    fun `criterion 9 - the cursor of the other status, a count or time that is not a number, and the old format are invalid_cursor`() {
        repeat(2) { caseOf(reportedPost("SPAM")) }
        val open = requireNotNull(queue.list(CaseStatus.OPEN, null, 1).nextCursor)
        val url = { text: String -> Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray()) }
        val id = UUID.randomUUID()

        assertRefused(400, "invalid_cursor") { queue.list(CaseStatus.RESOLVED, open, null) }
        for (bad in listOf("open:abc:$id", "open:99999999999999999999:$id", "open:-1:$id", "open:$id", "5:$id", "resolved:5:$id")) {
            assertRefused(400, "invalid_cursor") { queue.list(CaseStatus.OPEN, url(bad), null) }
        }
        for (bad in listOf("resolved:abc:$id", "resolved:99999999999999999999:$id", "resolved:-1:$id", "open:5:$id", "5:$id")) {
            assertRefused(400, "invalid_cursor") { queue.list(CaseStatus.RESOLVED, url(bad), null) }
        }
        queue.list(CaseStatus.OPEN, open, null)
    }

    @Test
    fun `criterion 56 - a page of 20 cases costs the same statements as a page of 2`() {
        // Four reports each, more than any other test makes, so these cases lead the queue; posts and comments alternate.
        repeat(10) {
            val post = publish()
            val comment = comment(publish())
            repeat(4) { report(post) }
            repeat(4) { reportComment(comment) }
        }
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true

        stats.clear()
        val small = queue.list(CaseStatus.OPEN, null, 2)
        val twoCases = stats.prepareStatementCount
        stats.clear()
        val large = queue.list(CaseStatus.OPEN, null, 20)
        val twentyCases = stats.prepareStatementCount

        assertEquals(setOf("POST", "COMMENT"), small.items.map { it.targetType.name }.toSet())
        assertEquals(20, large.items.size)
        assertEquals(setOf("POST", "COMMENT"), large.items.map { it.targetType.name }.toSet())
        // page + reasons (one batch) + posts (one batch) + comments (one batch)
        assertEquals(4, twoCases)
        assertEquals(twoCases, twentyCases)
    }
}
