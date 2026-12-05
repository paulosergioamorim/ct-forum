package br.edu.ctforum.integration.content.attachment

import br.edu.ctforum.content.attachment.internal.AttachmentCleanup
import br.edu.ctforum.content.attachment.internal.AttachmentServiceImpl
import br.edu.ctforum.content.attachment.internal.ObjectStorage
import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.moderation.internal.ModerationService
import br.edu.ctforum.moderation.internal.ReportOutcome
import br.edu.ctforum.moderation.internal.ReportQueueService
import br.edu.ctforum.moderation.internal.ReportReason
import br.edu.ctforum.moderation.internal.ReportService
import br.edu.ctforum.profile.internal.ProfileServiceImpl
import br.edu.ctforum.support.AttachmentFixture
import br.edu.ctforum.support.ContentFixture
import br.edu.ctforum.support.MovableClock
import br.edu.ctforum.support.SampleFiles
import br.edu.ctforum.support.StorageIntegrationTest
import br.edu.ctforum.support.Uploads
import br.edu.ctforum.support.assertRefused
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.scheduling.config.FixedDelayTask
import org.springframework.scheduling.config.ScheduledTaskHolder
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.Duration
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Files dying with their post and the cleanup (plan attachments S4, criteria 21-25). The database is shared and the
 * clock only moves forward, so each test looks at its own files.
 */
@StorageIntegrationTest
class AttachmentLifecycleServiceTest {
    @Autowired
    lateinit var attachments: AttachmentServiceImpl

    @Autowired
    lateinit var cleanup: AttachmentCleanup

    @Autowired
    lateinit var storage: ObjectStorage

    @Autowired
    lateinit var posts: PostServiceImpl

    @Autowired
    lateinit var categories: CategoryServiceImpl

    @Autowired
    lateinit var profiles: ProfileServiceImpl

    @Autowired
    lateinit var moderation: ModerationService

    @Autowired
    lateinit var reports: ReportService

    @Autowired
    lateinit var queue: ReportQueueService

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var clock: MovableClock

    @Autowired
    lateinit var transactions: PlatformTransactionManager

    @Autowired
    lateinit var scheduled: List<ScheduledTaskHolder>

    private val content by lazy { ContentFixture(categories, posts, profiles) }
    private val files by lazy { AttachmentFixture(attachments, jdbc) }
    private val categoryId by lazy { content.category() }

    private fun publish(
        author: UUID,
        ids: List<UUID>,
    ) = posts.create(categoryId, author, "Um título", "corpo", isStaff = false, attachmentIds = ids).id

    private fun stored(key: String) = storage.sizeOf(key) != null

    private fun assertDeleted(
        id: UUID,
        key: String,
    ) {
        assertNull(files.statusOf(id))
        assertEquals(false, stored(key))
    }

    private fun assertHeld(
        id: UUID,
        key: String,
        status: String,
    ) {
        assertEquals(status, files.statusOf(id))
        assertEquals(true, stored(key))
    }

    private fun pass(time: Duration) {
        clock.advance(time)
        cleanup.run()
    }

    @Test
    fun `criterion 21 - the files of a post its author deletes go at the next cleanup`() {
        val author = content.user()
        val id = files.ready(author)
        val key = files.keyOf(id)
        val post = publish(author, listOf(id))
        clock.advance(Duration.ofMinutes(5))
        posts.delete(post, author)
        assertHeld(id, key, "DISCARDED")
        assertEquals(emptyList(), posts.attachmentsForModeration(post))
        cleanup.run()
        assertDeleted(id, key)
    }

    @Test
    fun `criterion 22 - the files of a removed post are kept for 90 days`() {
        val author = content.user()
        val id = files.ready(author)
        val key = files.keyOf(id)
        val post = publish(author, listOf(id))
        moderation.removePost(content.user(), post, "motivo")
        assertEquals("RETAINED", files.statusOf(id))
        pass(Duration.ofDays(89))
        assertHeld(id, key, "RETAINED")
        pass(Duration.ofDays(1).plusSeconds(1))
        assertDeleted(id, key)
        assertEquals(emptyList(), posts.attachmentsForModeration(post))
    }

    @Test
    fun `criterion 22 - resolving a report with a removal retains the files, dismissing it does not`() {
        val author = content.user()
        val id = files.ready(author)
        val post = publish(author, listOf(id))

        fun reportAndResolve(
            outcome: ReportOutcome,
            reason: String?,
        ) {
            reports.reportPost(content.user(), post, ReportReason.SPAM, null)
            val case =
                jdbc.queryForObject(
                    "SELECT id FROM report_case WHERE target_id = ? AND status = 'OPEN'",
                    UUID::class.java,
                    post,
                )
            queue.resolve(content.user(), requireNotNull(case), outcome, reason)
        }
        reportAndResolve(ReportOutcome.DISMISSED, null)
        assertEquals("LINKED", files.statusOf(id))
        reportAndResolve(ReportOutcome.ACTIONED, "motivo")
        assertEquals("RETAINED", files.statusOf(id))
        assertEquals(
            true,
            jdbc.queryForObject(
                "SELECT purge_at = ?::timestamptz + interval '90 days' FROM attachment WHERE id = ?",
                Boolean::class.java,
                clock.instant().toString(),
                id,
            ),
        )
    }

    @Test
    fun `criterion 23 - moderation sees the files on a post and those retained, with working urls`() {
        val author = content.user()
        val kept = files.ready(author)
        val takenOff = files.ready(author)
        val post = publish(author, listOf(takenOff, kept))
        posts.edit(post, author, null, null, listOf(kept))
        assertEquals(listOf(kept), posts.attachmentsForModeration(post).map { it.id })
        posts.removeByModerator(post)
        val evidence = posts.attachmentsForModeration(post).single()
        assertEquals(kept, evidence.id)
        assertEquals(200, Uploads.get(evidence.url).statusCode())
        assertEquals(emptyList(), posts.get(post, author).attachments)
        assertRefused(404, "attachment_not_found") { attachments.confirm(kept, author) }
        assertRefused(404, "post_not_found") { posts.attachmentsForModeration(UUID.randomUUID()) }
    }

    @Test
    fun `criterion 24 - a file unconfirmed or unlinked goes after 24 hours, one on a post never`() {
        val author = content.user()
        val linked = files.ready(author)
        publish(author, listOf(linked))
        val upload = files.pending(author)
        assertEquals(200, Uploads.put(upload.uploadUrl, upload.uploadHeaders, SampleFiles.png()))
        val unlinked = files.ready(author)
        val keys = listOf(upload.id, unlinked, linked).associateWith(files::keyOf)
        pass(Duration.ofHours(23))
        assertHeld(upload.id, keys.getValue(upload.id), "PENDING")
        assertHeld(unlinked, keys.getValue(unlinked), "READY")
        pass(Duration.ofHours(1).plusSeconds(1))
        assertDeleted(upload.id, keys.getValue(upload.id))
        assertDeleted(unlinked, keys.getValue(unlinked))
        assertHeld(linked, keys.getValue(linked), "LINKED")
    }

    @Test
    fun `criterion 24 - the 24 hours of a confirmed file count from its confirmation`() {
        val author = content.user()
        val upload = files.pending(author)
        assertEquals(200, Uploads.put(upload.uploadUrl, upload.uploadHeaders, SampleFiles.png()))
        clock.advance(Duration.ofHours(23))
        attachments.confirm(upload.id, author)
        pass(Duration.ofHours(23))
        assertEquals("READY", files.statusOf(upload.id))
    }

    @Test
    fun `criterion 25 - the cleanup is scheduled every hour`() {
        val cleanups =
            scheduled
                .flatMap { it.scheduledTasks }
                .map { it.task }
                .filter { AttachmentCleanup::class.java.name in it.toString() }
        assertEquals(listOf(Duration.ofHours(1)), cleanups.map { (it as FixedDelayTask).intervalDuration })
    }

    @Test
    fun `criterion 25 - no row goes before its upload url has expired`() {
        val author = content.user()
        val id = files.ready(author)
        val key = files.keyOf(id)
        posts.delete(publish(author, listOf(id)), author)
        pass(Duration.ofMinutes(5).minusSeconds(1))
        assertHeld(id, key, "DISCARDED")
        pass(Duration.ofSeconds(1))
        assertDeleted(id, key)
    }

    @Test
    fun `criterion 25 - what the storage fails to delete stays, unusable, and is tried again, without holding the others`() {
        val author = content.user()
        val stuck = files.ready(author)
        val other = files.ready(author)
        val key = files.keyOf(stuck)
        val otherKey = files.keyOf(other)
        // The real storage refuses a key it cannot hold, so deleting this one fails.
        val refused = "attachments/" + "x".repeat(2000)
        jdbc.update("UPDATE attachment SET storage_key = ? WHERE id = ?", refused, stuck)
        try {
            // The stuck file is due first, so the other one is reached only if the failure does not stop the run.
            jdbc.update("UPDATE attachment SET purge_at = purge_at - interval '1 hour' WHERE id = ?", stuck)
            pass(Duration.ofHours(25))
            assertEquals("DISCARDED", files.statusOf(stuck))
            assertDeleted(other, otherKey)
            assertRefused(422, "attachment_not_usable") { publish(author, listOf(stuck)) }
            assertRefused(404, "attachment_not_found") { attachments.confirm(stuck, author) }
        } finally {
            jdbc.update("UPDATE attachment SET storage_key = ? WHERE id = ?", key, stuck)
        }
        cleanup.run()
        assertDeleted(stuck, key)
    }

    @Test
    fun `criterion 25 - a file a post takes after the cleanup chose it stays on the post`() {
        val author = content.user()
        val id = files.ready(author)
        val key = files.keyOf(id)
        clock.advance(Duration.ofHours(25))
        Executors.newSingleThreadExecutor().use { pool ->
            val running =
                TransactionTemplate(transactions).execute {
                    // Not committed yet: the cleanup still reads the file as due, and then waits for its row.
                    publish(author, listOf(id))
                    pool.submit { cleanup.run() }.also { awaitBlockedWriter() }
                }
            requireNotNull(running).get()
        }
        assertHeld(id, key, "LINKED")
    }

    private fun awaitBlockedWriter() {
        val deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos()
        while (jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Int::class.java) == 0) {
            check(System.nanoTime() < deadline) { "The cleanup never reached the row" }
            Thread.sleep(20)
        }
    }

    @Test
    fun `a removal or a deletion that meets an edit leaves no file on the post and the post gone`() {
        val author = content.user()
        listOf<(UUID) -> Unit>({ posts.removeByModerator(it) }, { posts.delete(it, author) }).forEach { end ->
            val post = publish(author, listOf(files.ready(author)))
            val added = files.ready(author)
            val results = files.together({ posts.edit(post, author, "Outro título", null, listOf(added)) }, { end(post) })
            assertTrue(results[1].isSuccess, "$results")
            assertTrue(posts.get(post, author).status.name != "ACTIVE")
            assertEquals(
                0,
                jdbc.queryForObject("SELECT count(*) FROM attachment WHERE post_id = ? AND status = 'LINKED'", Int::class.java, post),
            )
        }
    }
}
