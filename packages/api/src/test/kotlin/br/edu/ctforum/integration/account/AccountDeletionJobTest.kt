package br.edu.ctforum.integration.account

import br.edu.ctforum.account.internal.AccountDeletionJob
import br.edu.ctforum.content.attachment.internal.AttachmentServiceImpl
import br.edu.ctforum.content.comment.internal.CommentVoteService
import br.edu.ctforum.content.post.internal.PostVoteService
import br.edu.ctforum.moderation.internal.ModerationService
import br.edu.ctforum.moderation.internal.ReportReason
import br.edu.ctforum.moderation.internal.ReportService
import br.edu.ctforum.support.AttachmentFixture
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestClockConfig
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestTokens
import br.edu.ctforum.support.TestUser
import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import org.junit.jupiter.api.Test
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import java.time.Duration
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The hourly job after the erasure: what waits for the confirmation of an administrator, the warning about it and the
 * last erasure (plan lgpd S5, criteria 31, 33 and 34). Listing and confirming are in `IdentityDeletionServiceTest`.
 */
@IntegrationTest
@Import(TestJwtConfig::class, TestClockConfig::class)
class AccountDeletionJobTest : AccountErasureFixture() {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var postVotes: PostVoteService

    @Autowired
    lateinit var commentVotes: CommentVoteService

    @Autowired
    lateinit var attachmentService: AttachmentServiceImpl

    @Autowired
    lateinit var reports: ReportService

    @Autowired
    lateinit var moderation: ModerationService

    private val files by lazy { AttachmentFixture(attachmentService, jdbc) }

    private fun requests(sub: UUID) = count("SELECT count(*) FROM account_deletion WHERE sub = ?", sub)

    /** What one run of the job writes to its log, from this thread. */
    private fun logOfARun(): List<ILoggingEvent> {
        val logger = LoggerFactory.getLogger(AccountDeletionJob::class.java) as Logger
        val appender = ListAppender<ILoggingEvent>().apply { start() }
        logger.addAppender(appender)
        try {
            job.run()
        } finally {
            logger.detachAppender(appender)
        }
        val thread = Thread.currentThread().name
        return appender.list.filter { it.threadName == thread }
    }

    /** The database is shared with other suites, and the warning counts every account of it. */
    private fun forgetEveryRequest() = jdbc.update("DELETE FROM account_deletion")

    @Test
    fun `criterion 33 - without a confirmation the request stays and the token is refused, however long`() {
        val ana = user()
        val token = "Bearer ${TestTokens.token(sub = ana.sub.toString(), username = ana.nickname)}"

        erase(ana)
        clock.advance(Duration.ofDays(365))
        job.run()

        assertTrue(isErased(ana))
        assertEquals(1, count("SELECT count(*) FROM account_deletion WHERE sub = ? AND identity_deleted_at IS NULL", ana.sub))
        assertEquals(setOf("account_deletion.sub"), placesNaming(ana.sub))
        mvc.get("/api/v1/me") { header("Authorization", token) }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("account_deleted") }
        }
    }

    @Test
    fun `criterion 34 - one warning tells how many await and how long the oldest has, and names nobody`() {
        forgetEveryRequest()
        val ana = user()
        val bia = user()
        val anaPseudonym = erase(ana)
        clock.advance(Duration.ofDays(2))
        val biaPseudonym = erase(bia)
        clock.advance(Duration.ofHours(5))

        val events = logOfARun()

        val warning = events.single()
        assertEquals(Level.WARN, warning.level)
        assertEquals(
            "Erased accounts awaiting the deletion of their Keycloak user: 2; the oldest has waited 9 days and 5 hours. " +
                "See GET /api/v1/admin/account-deletions",
            warning.formattedMessage,
        )
        // Everything the event carries, not only the text: an appender may write the rest too.
        val written =
            "${warning.formattedMessage} ${warning.argumentArray.orEmpty().toList()} ${warning.mdcPropertyMap} " +
                "${warning.keyValuePairs.orEmpty()} ${warning.throwableProxy?.message.orEmpty()}"
        listOf(ana.sub, bia.sub, anaPseudonym, biaPseudonym).forEach { assertFalse(it.toString() in written, written) }
        listOf(ana.nickname, bia.nickname, "@").forEach { assertFalse(it in written, written) }
        assertNull(warning.throwableProxy)

        identities.confirm(ana.sub)
        val after = logOfARun().single { it.level == Level.WARN }
        assertTrue("user: 1; the oldest has waited 0 days and 5 hours." in after.formattedMessage, after.formattedMessage)
    }

    @Test
    fun `criterion 34 - with nothing awaiting a confirmation there is no warning`() {
        forgetEveryRequest()
        assertEquals(emptyList(), logOfARun())

        val gone = user()
        erase(gone)
        identities.confirm(gone.sub)
        // Still in its 7 days.
        ask(user())

        assertEquals(emptyList(), logOfARun())
    }

    @Test
    fun `criterion 31 - 24 hours after the confirmation, what was written under the old sub goes too and no table holds it`() {
        val ana = user()
        val bruno = user(role = "MODERATOR")
        val brunoPost = id(publish(bruno))
        val brunoComment = id(comment(brunoPost.toString(), bruno))
        reports.reportPost(ana.sub, brunoPost, ReportReason.SPAM, "antes da exclusão")
        val pseudonym = erase(ana, eraseContent = true)
        identities.confirm(ana.sub)
        assertEquals(setOf("account_deletion.sub"), placesNaming(ana.sub))

        // What was under way while the account was erased, and landed under the old sub afterwards.
        val straggler = TestUser(ana.sub, ana.nickname, "")
        profileService.ensureProfile(ana.sub, ana.nickname)
        val post = id(publish(straggler, title = "Atrasado", body = "texto atrasado"))
        val deletedComment = id(comment(brunoPost.toString(), straggler, "resposta atrasada"))
        delete("comments", deletedComment.toString(), straggler)
        comment(brunoPost.toString(), straggler, "outra atrasada", brunoComment.toString())
        comment(post.toString(), bruno, "resposta ao atrasado")
        postVotes.vote(brunoPost, ana.sub, 1, isStaff = false)
        commentVotes.vote(brunoComment, ana.sub, 1, isStaff = false)
        val file = files.pending(ana.sub).id
        // A report the pseudonym already holds: given to it again, it would break the one report per user and target.
        reports.reportPost(ana.sub, brunoPost, ReportReason.SPAM, "de novo")
        reports.reportComment(ana.sub, brunoComment, ReportReason.SPAM, "outra denúncia")
        moderation.ban(bruno.sub, ana.sub, "motivo do banimento atrasado")
        settle()
        val publication = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO event_publication (id, listener_id, event_type, serialized_event, publication_date, status, completion_attempts)
            VALUES (?, 'x', 'br.edu.ctforum.content.PostPublished', ?, now(), 'ABANDONED', 0)
            """,
            publication,
            """{"postId":"$post","authorSub":"${ana.sub}","mentionedSubs":[]}""",
        )
        try {
            val left = placesNaming(ana.sub)
            assertEquals(
                setOf(
                    "account_deletion.sub",
                    "attachment.owner_sub",
                    "comment.author_sub",
                    "comment_vote.user_sub",
                    "event_publication.serialized_event",
                    "moderation_action.target_id",
                    "notification.actor_sub",
                    "notification.recipient_sub",
                    "post.author_sub",
                    "post_vote.user_sub",
                    "report.reporter_sub",
                    "user_profile.sub",
                ),
                left,
            )
            val scores = { jdbc.queryForList("SELECT id, score FROM post UNION ALL SELECT id, score FROM comment ORDER BY id") }
            val scored = scores()

            clock.advance(Duration.ofHours(24).minusSeconds(1))
            job.run()

            assertEquals(left, placesNaming(ana.sub))

            clock.advance(Duration.ofSeconds(1))
            job.run()

            assertEquals(emptySet(), placesNaming(ana.sub))
            assertEquals(0, requests(ana.sub))
            assertEquals(pseudonym, uuid("SELECT author_sub FROM post WHERE id = ?", post))
            assertEquals("", text("SELECT body FROM post WHERE id = ?", post))
            assertEquals("", text("SELECT body FROM comment WHERE id = ?", deletedComment))
            assertEquals("DISCARDED", files.statusOf(file))
            assertEquals(2, count("SELECT count(*) FROM report WHERE reporter_sub = ? AND details IS NULL", pseudonym))
            assertEquals(0, count("SELECT count(*) FROM notification WHERE recipient_sub = ? OR actor_sub = ?", pseudonym, pseudonym))
            assertEquals(1, count("SELECT count(*) FROM moderation_action WHERE target_id = ? AND reason IS NULL", pseudonym))
            assertEquals(scored, scores())
            assertEquals(1, count("SELECT count(*) FROM user_profile WHERE sub = ? AND deleted", pseudonym))
            val stored = requireNotNull(text("SELECT serialized_event FROM event_publication WHERE id = ?", publication))
            assertTrue(pseudonym.toString() in stored, stored)
        } finally {
            jdbc.update("DELETE FROM event_publication WHERE id = ?", publication)
        }
    }

    @Test
    fun `criterion 31 - if the last erasure fails nothing changes and the request stays for the next run`() {
        val ana = user()
        erase(ana)
        identities.confirm(ana.sub)
        profileService.ensureProfile(ana.sub, ana.nickname)
        jdbc.execute(
            """
            CREATE FUNCTION refuse_profile_delete() RETURNS trigger LANGUAGE plpgsql AS 'BEGIN RAISE EXCEPTION ''no''; END';
            CREATE TRIGGER refuse_profile_delete BEFORE DELETE ON user_profile
            FOR EACH ROW WHEN (OLD.sub = '${ana.sub}') EXECUTE FUNCTION refuse_profile_delete();
            """,
        )
        try {
            clock.advance(Duration.ofHours(24))
            job.run()

            assertEquals(1, requests(ana.sub))
            assertTrue(hasProfile(ana))
        } finally {
            jdbc.execute("DROP TRIGGER refuse_profile_delete ON user_profile; DROP FUNCTION refuse_profile_delete();")
        }

        job.run()

        assertEquals(0, requests(ana.sub))
        assertEquals(emptySet(), placesNaming(ana.sub))
    }
}
