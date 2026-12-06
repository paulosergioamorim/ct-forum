package br.edu.ctforum.integration.account

import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.content.PostPublished
import br.edu.ctforum.content.attachment.internal.AttachmentCleanup
import br.edu.ctforum.content.attachment.internal.AttachmentServiceImpl
import br.edu.ctforum.content.comment.internal.CommentVoteService
import br.edu.ctforum.content.post.internal.PostVoteService
import br.edu.ctforum.course.internal.CourseServiceImpl
import br.edu.ctforum.moderation.internal.ModerationService
import br.edu.ctforum.moderation.internal.ReportOutcome
import br.edu.ctforum.moderation.internal.ReportQueueService
import br.edu.ctforum.moderation.internal.ReportReason
import br.edu.ctforum.moderation.internal.ReportService
import br.edu.ctforum.shared.DomainEvents
import br.edu.ctforum.support.AttachmentFixture
import br.edu.ctforum.support.StorageIntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestUser
import br.edu.ctforum.support.assertRefused
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.sql.Timestamp
import java.time.Duration
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The erasure of an account in the API (plan lgpd criteria 12-20 and 22-24). The refused token is in `ErasedAccountControllerTest`. */
@StorageIntegrationTest
@Import(TestJwtConfig::class)
class AccountErasureServiceTest : AccountErasureFixture() {
    @Autowired
    lateinit var postVotes: PostVoteService

    @Autowired
    lateinit var commentVotes: CommentVoteService

    @Autowired
    lateinit var attachmentService: AttachmentServiceImpl

    @Autowired
    lateinit var cleanup: AttachmentCleanup

    @Autowired
    lateinit var courses: CourseServiceImpl

    @Autowired
    lateinit var reports: ReportService

    @Autowired
    lateinit var queue: ReportQueueService

    @Autowired
    lateinit var moderation: ModerationService

    @Autowired
    lateinit var events: DomainEvents

    @Autowired
    lateinit var txManager: PlatformTransactionManager

    private val files by lazy { AttachmentFixture(attachmentService, jdbc) }

    private fun caseOf(target: UUID): UUID = uuid("SELECT id FROM report_case WHERE target_id = ?", target)

    private fun publishWithFile(
        author: TestUser,
        file: UUID,
    ): UUID = postService.create(id(categoryId), author.sub, "Um título", "corpo", false, listOf(file)).id

    private fun row(
        table: String,
        id: UUID,
    ): Map<String, Any?> = jdbc.queryForMap("SELECT * FROM $table WHERE id = ?", id)

    /** One account named in every table that can name one, and other users around it. It is a moderator who was also punished. */
    private inner class Story {
        val ana = user(role = "MODERATOR")
        val bruno = user()
        val carla = user()
        val course = courses.create("Curso ${UUID.randomUUID()}").id

        init {
            profileService.updateMe(ana.sub, null, course)
        }

        val active = id(publish(ana, title = "Post ativo", body = "texto do post ativo"))
        val deleted = id(publish(ana, title = "Post apagado", body = "texto que apaguei"))
        val removed = id(publish(ana, title = "Post removido", body = "texto removido"))

        val brunoPost = id(publish(bruno, title = "Post alheio", body = "texto alheio"))
        val brunoComment = id(comment(brunoPost.toString(), bruno, "comentário alheio"))
        val reply = id(comment(brunoPost.toString(), ana, "minha resposta", brunoComment.toString()))
        val answer = id(comment(brunoPost.toString(), carla, "resposta à resposta", reply.toString()))
        val deletedComment = id(comment(brunoPost.toString(), ana, "comentário que apaguei"))
        val removedComment = id(comment(brunoPost.toString(), ana, "comentário removido"))

        val replyToAna = id(comment(active.toString(), bruno, "resposta para você"))
        val mentionOfCarla = id(publish(bruno, body = "olá @${carla.nickname}"))

        val pendingFile = files.pending(ana.sub).id
        val readyFile = files.ready(ana.sub)
        val linkedFile = files.ready(ana.sub)
        val filePost = publishWithFile(ana, linkedFile)
        val retainedFile = files.ready(ana.sub)
        val removedFilePost = publishWithFile(ana, retainedFile)

        init {
            delete("posts", deleted.toString(), ana)
            delete("comments", deletedComment.toString(), ana)

            postVotes.vote(brunoPost, ana.sub, 1, isStaff = true)
            commentVotes.vote(brunoComment, ana.sub, -1, isStaff = true)
            postVotes.vote(brunoPost, carla.sub, 1, isStaff = false)
            postVotes.vote(active, bruno.sub, 1, isStaff = false)

            reports.reportPost(ana.sub, brunoPost, ReportReason.SPAM, "isto é propaganda")
            reports.reportPost(carla.sub, brunoPost, ReportReason.SPAM, "detalhe de outra pessoa")

            moderation.removePost(bruno.sub, removed, "motivo da remoção do post")
            moderation.removePost(bruno.sub, removedFilePost, "motivo da remoção do arquivo")
            moderation.removeComment(bruno.sub, removedComment, "motivo da remoção do comentário")
            moderation.ban(bruno.sub, ana.sub, "motivo do banimento")
            moderation.unban(bruno.sub, ana.sub)
            moderation.ban(bruno.sub, ana.sub, "motivo do segundo banimento")

            // What Ana did as a moderator.
            reports.reportComment(bruno.sub, answer, ReportReason.SPAM, null)
            queue.resolve(ana.sub, caseOf(answer), ReportOutcome.DISMISSED, null)
            moderation.removePost(ana.sub, mentionOfCarla, "motivo escrito por quem sai")
            settle()
        }
    }

    @Test
    fun `criterion 12 - one second before the date nothing changes, and from it the sub is in no table but account_deletion`() {
        val story = Story()
        // An event that was published and is still to be consumed.
        val publication = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO event_publication (id, listener_id, event_type, serialized_event, publication_date, status, completion_attempts)
            VALUES (?, 'x', 'br.edu.ctforum.content.PostPublished', ?, now(), 'ABANDONED', 0)
            """,
            publication,
            """{"postId":"${story.active}","authorSub":"${story.ana.sub}","mentionedSubs":["${story.ana.sub}"]}""",
        )
        try {
            ask(story.ana)
            val before = placesNaming(story.ana.sub)
            clock.advance(Duration.ofDays(7).minusSeconds(1))
            job.run()
            assertFalse(isErased(story.ana))
            assertEquals(before, placesNaming(story.ana.sub))
            // Not vacuous: the account is named all over the schema.
            assertEquals(
                setOf(
                    "account_deletion.sub",
                    "attachment.owner_sub",
                    "comment.author_sub",
                    "comment_vote.user_sub",
                    "event_publication.serialized_event",
                    "moderation_action.actor_sub",
                    "moderation_action.target_id",
                    "notification.actor_sub",
                    "notification.recipient_sub",
                    "post.author_sub",
                    "post_vote.user_sub",
                    "report.reporter_sub",
                    "report_case.resolved_by",
                    "user_profile.sub",
                ),
                before,
            )

            clock.advance(Duration.ofSeconds(1))
            job.run()

            assertTrue(isErased(story.ana))
            assertEquals(setOf("account_deletion.sub"), placesNaming(story.ana.sub))
            val pseudonym = pseudonymOf(story.ana).toString()
            val stored = requireNotNull(text("SELECT serialized_event FROM event_publication WHERE id = ?", publication))
            assertEquals(2, stored.split(pseudonym).size - 1, stored)
        } finally {
            jdbc.update("DELETE FROM event_publication WHERE id = ?", publication)
        }
    }

    @Test
    fun `criterion 13 - everything that named the account names one new pseudonym, shown as usuario removido`() {
        val story = Story()
        val other = user()
        val otherPost = id(publish(other))

        val pseudonym = erase(story.ana)
        val otherPseudonym = erase(other)

        assertNotEquals(story.ana.sub, pseudonym)
        assertNotEquals(pseudonym, otherPseudonym)
        listOf(story.active, story.deleted, story.removed, story.filePost, story.removedFilePost)
            .forEach { assertEquals(pseudonym, uuid("SELECT author_sub FROM post WHERE id = ?", it)) }
        listOf(story.reply, story.deletedComment, story.removedComment)
            .forEach { assertEquals(pseudonym, uuid("SELECT author_sub FROM comment WHERE id = ?", it)) }
        listOf(story.pendingFile, story.readyFile, story.linkedFile, story.retainedFile)
            .forEach { assertEquals(pseudonym, uuid("SELECT owner_sub FROM attachment WHERE id = ?", it)) }
        assertEquals(1, count("SELECT count(*) FROM report WHERE reporter_sub = ?", pseudonym))
        assertEquals(pseudonym, uuid("SELECT resolved_by FROM report_case WHERE target_id = ?", story.answer))
        assertEquals(1, count("SELECT count(*) FROM moderation_action WHERE actor_sub = ?", pseudonym))
        assertEquals(3, count("SELECT count(*) FROM moderation_action WHERE target_id = ?", pseudonym))
        val author = requireNotNull(postService.get(story.active, story.bruno.sub).author)
        assertEquals(pseudonym, author.id)
        assertEquals("usuário removido", author.nickname)
        assertEquals("usuário removido", postService.get(otherPost, story.bruno.sub).author?.nickname)
        assertRefused(404, "user_not_found") { moderation.ban(story.bruno.sub, pseudonym, "motivo") }
        assertRefused(404, "user_not_found") { moderation.unban(story.bruno.sub, pseudonym) }
        assertNull(profileService.findSubsByNickname(setOf("usuário removido"))["usuário removido"])
    }

    @Test
    fun `criteria 14 and 16 - keeping the content leaves the active as it was and erases the text of what was deleted`() {
        val story = Story()
        val activeBefore = row("post", story.active)
        val replyBefore = row("comment", story.reply)

        val pseudonym = erase(story.ana, eraseContent = false)

        assertEquals(activeBefore + ("author_sub" to pseudonym), row("post", story.active))
        assertEquals(replyBefore + ("author_sub" to pseudonym), row("comment", story.reply))
        val deleted = row("post", story.deleted)
        assertEquals(listOf("", "", "", "DELETED_BY_AUTHOR"), listOf("title", "body", "body_text", "status").map { deleted[it] })
        assertEquals("", text("SELECT body FROM comment WHERE id = ?", story.deletedComment))
        // What a moderator removed is evidence: its text stays (AD-054).
        assertEquals("texto removido", text("SELECT body FROM post WHERE id = ?", story.removed))
        assertEquals("comentário removido", text("SELECT body FROM comment WHERE id = ?", story.removedComment))
    }

    @Test
    fun `criteria 15 and 16 - erasing the content deletes what was active, keeps the replies and leaves nothing to search`() {
        val word = "xilofone${UUID.randomUUID().toString().take(8).filter { it.isLetterOrDigit() }}"
        val story = Story()
        val searched = id(publish(story.ana, title = "Sobre $word", body = "um texto sobre $word"))
        assertEquals(listOf(searched), postService.search(word, null, null, null).items.map { it.id })

        erase(story.ana, eraseContent = true)

        listOf(story.active, story.deleted, searched).forEach {
            val post = row("post", it)
            assertEquals(listOf("", "", "", "DELETED_BY_AUTHOR"), listOf("title", "body", "body_text", "status").map { c -> post[c] })
        }
        listOf(story.reply, story.deletedComment).forEach {
            assertEquals("", text("SELECT body FROM comment WHERE id = ?", it))
            assertEquals("DELETED_BY_AUTHOR", text("SELECT status FROM comment WHERE id = ?", it))
        }
        assertEquals(emptyList(), postService.search(word, null, null, null).items)
        val roots = commentService.list(story.brunoPost, story.bruno.sub, null, null).items
        val reply = roots.single { it.id == story.brunoComment }.replies!!.single()
        assertEquals(ContentStatus.DELETED_BY_AUTHOR, reply.status)
        assertNull(reply.author)
        assertNull(reply.body)
        assertEquals("resposta à resposta", reply.replies!!.single().body)
        // Someone else's reply to the account's post stays, and so does what was removed (AD-054).
        assertEquals("resposta para você", text("SELECT body FROM comment WHERE id = ?", story.replyToAna))
        assertEquals("texto removido", text("SELECT body FROM post WHERE id = ?", story.removed))
        assertEquals("comentário removido", text("SELECT body FROM comment WHERE id = ?", story.removedComment))
    }

    @Test
    fun `criterion 17 - the files are discarded, and the retained ones stay until 90 days after the removal`() {
        val story = Story()
        val retainedUntil = jdbc.queryForObject("SELECT purge_at FROM attachment WHERE id = ?", Timestamp::class.java, story.retainedFile)

        erase(story.ana)

        listOf(story.pendingFile, story.readyFile, story.linkedFile).forEach { assertEquals("DISCARDED", files.statusOf(it)) }
        assertEquals("RETAINED", files.statusOf(story.retainedFile))
        assertEquals(
            retainedUntil,
            jdbc.queryForObject("SELECT purge_at FROM attachment WHERE id = ?", Timestamp::class.java, story.retainedFile),
        )
        cleanup.run()
        listOf(story.pendingFile, story.readyFile, story.linkedFile).forEach { assertNull(files.statusOf(it)) }
        assertEquals("RETAINED", files.statusOf(story.retainedFile))
        clock.advance(Duration.ofDays(83))
        cleanup.run()
        assertNull(files.statusOf(story.retainedFile))
    }

    @Test
    fun `criterion 18 - the votes go and every score stays, and the notifications received or caused go`() {
        val story = Story()
        val scores = { jdbc.queryForList("SELECT id, score FROM post UNION ALL SELECT id, score FROM comment ORDER BY id") }
        val before = scores()
        val received = count("SELECT count(*) FROM notification WHERE recipient_sub = ?", story.ana.sub)
        val caused = count("SELECT count(*) FROM notification WHERE actor_sub = ?", story.ana.sub)
        assertTrue(received > 0 && caused > 0)
        val others = "SELECT count(*) FROM notification WHERE recipient_sub = ? AND actor_sub <> ?"
        val carlas = count(others, story.carla.sub, story.ana.sub)
        assertTrue(carlas > 0)

        val pseudonym = erase(story.ana)

        assertEquals(before, scores())
        listOf(story.ana.sub, pseudonym).forEach {
            assertEquals(0, count("SELECT count(*) FROM post_vote WHERE user_sub = ?", it))
            assertEquals(0, count("SELECT count(*) FROM comment_vote WHERE user_sub = ?", it))
            assertEquals(0, count("SELECT count(*) FROM notification WHERE recipient_sub = ? OR actor_sub = ?", it, it))
        }
        assertEquals(1, count("SELECT count(*) FROM post_vote WHERE user_sub = ?", story.carla.sub))
        assertEquals(carlas, count(others, story.carla.sub, pseudonym))
    }

    @Test
    fun `criterion 19 - the details of its reports and the reasons of its bans and unbans go, cases and actions stay`() {
        val story = Story()
        val cases = count("SELECT count(*) FROM report_case")
        val actions = count("SELECT count(*) FROM moderation_action")

        val pseudonym = erase(story.ana)

        assertNull(text("SELECT details FROM report WHERE reporter_sub = ?", pseudonym))
        assertEquals("detalhe de outra pessoa", text("SELECT details FROM report WHERE reporter_sub = ?", story.carla.sub))
        assertEquals(
            listOf("BAN" to null, "UNBAN" to null, "BAN" to null),
            jdbc
                .queryForList("SELECT action, reason FROM moderation_action WHERE target_id = ? ORDER BY created_at, id", pseudonym)
                .map { it["action"] to it["reason"] },
        )
        assertEquals("motivo escrito por quem sai", text("SELECT reason FROM moderation_action WHERE actor_sub = ?", pseudonym))
        assertEquals("motivo da remoção do post", text("SELECT reason FROM moderation_action WHERE target_id = ?", story.removed))
        assertEquals(cases, count("SELECT count(*) FROM report_case"))
        assertEquals(actions, count("SELECT count(*) FROM moderation_action"))
    }

    @Test
    fun `criterion 20 - profile, ban and course are gone, and the nickname is never given again`() {
        val story = Story()
        val nickname = story.ana.nickname

        erase(story.ana)

        assertFalse(hasProfile(story.ana))
        listOf(nickname, nickname.uppercase()).forEach {
            assertRefused(409, "nickname_taken") { profileService.updateMe(story.carla.sub, it, null) }
        }
        assertEquals(story.carla.nickname, text("SELECT nickname FROM user_profile WHERE sub = ?", story.carla.sub))
        val newcomer = profileService.ensureProfile(UUID.randomUUID(), nickname.uppercase())
        assertNotEquals(nickname.lowercase(), newcomer.nickname.lowercase())
        assertFalse(newcomer.banned)
        assertNull(newcomer.courseId)
        // Only the hash is kept, linked to nothing.
        assertEquals(0, count("SELECT count(*) FROM user_profile WHERE lower(nickname) = lower(?)", nickname))
    }

    @Test
    fun `criterion 20 - a rename that meets the erasure of the nickname waits for it and is refused`() {
        val leaving = user()
        val other = user()
        ask(leaving)
        comeDue()

        whileErasureIsOpen({ job.run() }) { pool ->
            val rename = pool.submit<Unit> { profileService.updateMe(other.sub, leaving.nickname, null) }
            assertFailsWith<TimeoutException> { rename.get(500, TimeUnit.MILLISECONDS) }
            return@whileErasureIsOpen {
                assertRefused(409, "nickname_taken") {
                    runCatching { rename.get(10, TimeUnit.SECONDS) }.onFailure { throw it.cause ?: it }
                }
            }
        }
        assertEquals(other.nickname, text("SELECT nickname FROM user_profile WHERE sub = ?", other.sub))
    }

    @Test
    fun `criterion 15 - a comment edit or deletion that meets the erasure of the content does not bring the text back`() {
        listOf<(UUID, UUID) -> Unit>(
            { comment, author -> commentService.edit(comment, author, "texto da edição em curso") },
            { comment, author -> commentService.delete(comment, author) },
        ).forEach { change ->
            val leaving = user()
            val comment = id(comment(publish(user()), leaving, "texto original"))
            settle()
            ask(leaving, eraseContent = true)
            comeDue()

            whileErasureIsOpen({ job.run() }) { pool ->
                val late = pool.submit<Unit> { change(comment, leaving.sub) }
                assertFailsWith<TimeoutException> { late.get(500, TimeUnit.MILLISECONDS) }
                return@whileErasureIsOpen {
                    assertRefused(403, "not_author") {
                        runCatching { late.get(10, TimeUnit.SECONDS) }.onFailure { throw it.cause ?: it }
                    }
                }
            }

            assertEquals("", text("SELECT body FROM comment WHERE id = ?", comment))
            assertEquals("DELETED_BY_AUTHOR", text("SELECT status FROM comment WHERE id = ?", comment))
        }
    }

    @Test
    fun `criterion 31 - the last erasure also erases what landed late on the pseudonym`() {
        val leaving = user()
        val post = id(publish(leaving))
        val comment = id(comment(publish(user()), leaving))
        erase(leaving, eraseContent = true)
        // As a write under way during the first erasure could leave them.
        jdbc.update("UPDATE post SET status = 'ACTIVE', title = 't', body = 'tarde', body_text = 'tarde' WHERE id = ?", post)
        jdbc.update("UPDATE comment SET status = 'ACTIVE', body = 'tarde' WHERE id = ?", comment)
        jdbc.update("UPDATE account_deletion SET identity_deleted_at = ? WHERE sub = ?", Timestamp.from(clock.instant()), leaving.sub)
        clock.advance(Duration.ofHours(24))

        job.run()

        assertEquals(0, count("SELECT count(*) FROM account_deletion WHERE sub = ?", leaving.sub))
        listOf("post" to post, "comment" to comment).forEach { (table, id) ->
            assertEquals("", text("SELECT body FROM $table WHERE id = ?", id))
            assertEquals("DELETED_BY_AUTHOR", text("SELECT status FROM $table WHERE id = ?", id))
        }
    }

    @Test
    fun `criterion 20 - a new profile that meets the erasure of the nickname waits for it and gets another`() {
        val leaving = user()
        val newcomer = UUID.randomUUID()
        ask(leaving)
        comeDue()

        whileErasureIsOpen({ job.run() }) { pool ->
            val created = pool.submit<String> { profileService.ensureProfile(newcomer, leaving.nickname).nickname }
            assertFailsWith<TimeoutException> { created.get(500, TimeUnit.MILLISECONDS) }
            return@whileErasureIsOpen { assertNotEquals(leaving.nickname.lowercase(), created.get(10, TimeUnit.SECONDS).lowercase()) }
        }
    }

    /**
     * Runs [first] in a transaction left open while [meanwhile] starts what has to meet it; then commits and runs the
     * check that [meanwhile] answered.
     */
    private fun whileErasureIsOpen(
        first: () -> Unit,
        meanwhile: (ExecutorService) -> () -> Unit,
    ) {
        val pool = Executors.newFixedThreadPool(2)
        val done = CountDownLatch(1)
        val commit = CountDownLatch(1)
        try {
            val open =
                pool.submit {
                    TransactionTemplate(txManager).executeWithoutResult {
                        first()
                        done.countDown()
                        commit.await(20, TimeUnit.SECONDS)
                    }
                }
            assertTrue(done.await(10, TimeUnit.SECONDS))
            val check = meanwhile(pool)
            commit.countDown()
            open.get(10, TimeUnit.SECONDS)
            check()
        } finally {
            commit.countDown()
            pool.shutdown()
        }
    }

    @Test
    fun `criterion 22 - an event consumed after the erasure notifies nobody for or about the account`() {
        val leaving = user()
        val other = user()
        val third = user()
        val post = id(publish(other))
        val pseudonym = erase(leaving)

        // As the erasure rewrote the events still pending: they name the pseudonym.
        TransactionTemplate(txManager).executeWithoutResult {
            events.publish(PostPublished(post, pseudonym, setOf(third.sub), clock.instant()))
            events.publish(PostPublished(post, other.sub, setOf(pseudonym), clock.instant()))
        }
        settle()

        assertEquals(0, count("SELECT count(*) FROM notification WHERE recipient_sub = ? OR actor_sub = ?", pseudonym, pseudonym))
        assertEquals(0, count("SELECT count(*) FROM notification WHERE recipient_sub = ?", third.sub))
    }

    @Test
    fun `criterion 23 - a module that fails leaves that account whole, the others are erased, and the next run tries again`() {
        val failing = user()
        val fine = user()
        val moderator = user(role = "MODERATOR")
        val post = id(publish(failing))
        moderation.ban(moderator.sub, failing.sub, "motivo")
        settle()
        ask(failing, eraseContent = true)
        ask(fine)
        comeDue()
        jdbc.execute(
            "CREATE FUNCTION fail_erasure() RETURNS trigger LANGUAGE plpgsql AS 'BEGIN RAISE EXCEPTION ''boom''; END'",
        )
        jdbc.execute(
            """
            CREATE TRIGGER fail_erasure BEFORE UPDATE ON moderation_action FOR EACH ROW
            WHEN (OLD.target_id = '${failing.sub}') EXECUTE FUNCTION fail_erasure()
            """,
        )
        val before = placesNaming(failing.sub)
        try {
            job.run()

            assertFalse(isErased(failing))
            assertEquals(before, placesNaming(failing.sub))
            assertEquals("ACTIVE", text("SELECT status FROM post WHERE id = ?", post))
            assertTrue(hasProfile(failing))
            assertTrue(isErased(fine))
            assertFalse(hasProfile(fine))
        } finally {
            jdbc.execute("DROP TRIGGER fail_erasure ON moderation_action")
            jdbc.execute("DROP FUNCTION fail_erasure()")
        }

        job.run()

        assertTrue(isErased(failing))
        assertEquals("DELETED_BY_AUTHOR", text("SELECT status FROM post WHERE id = ?", post))
    }

    @Test
    fun `criterion 24 - a cancellation that got there first wins, and nothing is erased`() {
        val leaving = user()
        ask(leaving)
        comeDue()

        whileErasureIsOpen({ deletions.cancel(leaving.sub) }) { pool ->
            val run = pool.submit { job.run() }
            assertFailsWith<TimeoutException> { run.get(500, TimeUnit.MILLISECONDS) }
            return@whileErasureIsOpen { run.get(10, TimeUnit.SECONDS) }
        }

        assertTrue(hasProfile(leaving))
        assertEquals(0, count("SELECT count(*) FROM account_deletion WHERE sub = ?", leaving.sub))
    }

    @Test
    fun `criterion 24 - an erasure that got there first wins, and the cancellation is 409 deletion_in_progress`() {
        val leaving = user()
        ask(leaving)
        comeDue()

        whileErasureIsOpen({ job.run() }) { pool ->
            val cancel = pool.submit<Unit> { deletions.cancel(leaving.sub) }
            assertFailsWith<TimeoutException> { cancel.get(500, TimeUnit.MILLISECONDS) }
            return@whileErasureIsOpen {
                assertRefused(409, "deletion_in_progress") {
                    runCatching { cancel.get(10, TimeUnit.SECONDS) }.onFailure { throw it.cause ?: it }
                }
            }
        }

        assertTrue(isErased(leaving))
        assertFalse(hasProfile(leaving))
    }
}
