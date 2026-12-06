package br.edu.ctforum.integration.account

import br.edu.ctforum.moderation.internal.ModerationService
import br.edu.ctforum.moderation.internal.RemovalEvidenceExpiry
import br.edu.ctforum.moderation.internal.ReportOutcome
import br.edu.ctforum.moderation.internal.ReportQueueService
import br.edu.ctforum.moderation.internal.ReportReason
import br.edu.ctforum.moderation.internal.ReportService
import br.edu.ctforum.support.StorageIntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestUser
import br.edu.ctforum.support.assertRefused
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What a moderator removed from a deleted account ends with its evidence period (plan lgpd criteria 25-27). */
@StorageIntegrationTest
@Import(TestJwtConfig::class)
class AccountRemovedTextServiceTest : AccountErasureFixture() {
    @Autowired
    lateinit var moderation: ModerationService

    @Autowired
    lateinit var reports: ReportService

    @Autowired
    lateinit var queue: ReportQueueService

    @Autowired
    lateinit var evidence: RemovalEvidenceExpiry

    private val moderator by lazy { user(role = "MODERATOR") }
    private val reporter by lazy { user() }
    private val other by lazy { user() }
    private val otherPost by lazy { id(publish(other)) }

    /** A post and a comment of one author, to be removed in one of the two ways a moderator has. */
    private data class Written(
        val post: UUID,
        val comment: UUID,
    )

    private fun write(author: TestUser) =
        Written(
            id(publish(author, title = "Título que sai", body = "texto **que** sai")),
            id(comment(otherPost.toString(), author, "comentário que sai")),
        )

    private fun removeDirectly(written: Written) {
        moderation.removePost(moderator.sub, written.post, "motivo direto do post")
        moderation.removeComment(moderator.sub, written.comment, "motivo direto do comentário")
    }

    private fun removeByReport(written: Written) {
        reports.reportPost(reporter.sub, written.post, ReportReason.SPAM, null)
        reports.reportComment(reporter.sub, written.comment, ReportReason.SPAM, null)
        listOf(written.post to "motivo da denúncia do post", written.comment to "motivo da denúncia do comentário")
            .forEach { (target, reason) ->
                val case = uuid("SELECT id FROM report_case WHERE target_id = ?", target)
                queue.resolve(moderator.sub, case, ReportOutcome.ACTIONED, reason)
            }
    }

    /** Written and removed both ways. */
    private fun removedBothWays(author: TestUser): List<Written> {
        val direct = write(author).also(::removeDirectly)
        val reported = write(author).also(::removeByReport)
        return listOf(direct, reported)
    }

    private fun advanceTo(moment: Instant) = clock.advance(Duration.between(clock.instant(), moment))

    private fun postText(id: UUID) =
        jdbc.queryForMap("SELECT title, body, body_text FROM post WHERE id = ?", id).let {
            listOf(it["title"], it["body"], it["body_text"])
        }

    private fun commentText(id: UUID) = text("SELECT body FROM comment WHERE id = ?", id)

    private fun reason(target: UUID) = text("SELECT reason FROM moderation_action WHERE target_id = ?", target)

    private fun removedAt(
        table: String,
        id: UUID,
    ): Instant? = jdbc.queryForObject("SELECT removed_at FROM $table WHERE id = ?", Timestamp::class.java, id)?.toInstant()

    private fun assertKept(written: Written) {
        assertEquals(listOf("Título que sai", "texto **que** sai", "texto que sai"), postText(written.post))
        assertEquals("comentário que sai", commentText(written.comment))
        listOf(written.post, written.comment).forEach { assertEquals(true, reason(it)?.startsWith("motivo"), "reason of $it") }
    }

    private fun assertErased(written: Written) {
        assertEquals(listOf("", "", ""), postText(written.post))
        assertEquals("", commentText(written.comment))
        listOf("post" to written.post, "comment" to written.comment).forEach { (table, target) ->
            assertNull(reason(target), "reason of the $table")
            // The content stays removed and the record of the removal stays.
            assertEquals("REMOVED_BY_MODERATOR", text("SELECT status FROM $table WHERE id = ?", target))
            assertEquals(1, count("SELECT count(*) FROM moderation_action WHERE target_id = ?", target))
        }
    }

    @Test
    fun `criterion 25 - a removal takes its time from the clock, and a refused one changes nothing`() {
        val author = user()
        val active = write(author)
        clock.advance(Duration.ofDays(3))
        val removed = removedBothWays(author)
        val at = clock.instant()

        clock.advance(Duration.ofDays(1))
        assertRefused(409, "content_removed") { moderation.removePost(moderator.sub, removed[0].post, "de novo") }
        assertRefused(409, "content_removed") { moderation.removeComment(moderator.sub, removed[0].comment, "de novo") }

        removed.forEach {
            assertEquals(at, removedAt("post", it.post))
            assertEquals(at, removedAt("comment", it.comment))
        }
        assertNull(removedAt("post", active.post))
        assertNull(removedAt("comment", active.comment))
    }

    @Test
    fun `criterion 25 - removed text and reason stay 90 days after the removal and go after that, whatever eraseContent`() {
        val keeping = user()
        val erasing = user()
        val removed = removedBothWays(keeping) + removedBothWays(erasing)
        val at = clock.instant()
        settle()
        ask(keeping, eraseContent = false)
        ask(erasing, eraseContent = true)
        comeDue()
        job.run()
        assertEquals(listOf(true, true), listOf(isErased(keeping), isErased(erasing)))
        removed.forEach(::assertKept)

        listOf(Duration.ofDays(89), Duration.ofDays(90).minusSeconds(1)).forEach { age ->
            advanceTo(at.plus(age))
            evidence.run()
            removed.forEach(::assertKept)
        }

        advanceTo(at.plus(Duration.ofDays(90).plusSeconds(1)))
        evidence.run()
        removed.forEach(::assertErased)
        evidence.run()
        removed.forEach(::assertErased)
    }

    @Test
    fun `criterion 25 - what was removed more than 90 days before the erasure goes in the same run, the rest waits`() {
        val keeping = user()
        val erasing = user()
        val old = removedBothWays(keeping) + removedBothWays(erasing)
        clock.advance(Duration.ofDays(84))
        val recent = listOf(write(keeping).also(::removeDirectly), write(erasing).also(::removeByReport))
        settle()
        ask(keeping, eraseContent = false)
        ask(erasing, eraseContent = true)
        comeDue()
        old.forEach(::assertKept)

        // The erasure job alone: the hourly end of the evidence period has not run.
        job.run()

        old.forEach(::assertErased)
        recent.forEach(::assertKept)
    }

    @Test
    fun `criterion 26 - removing the kept content of an erased account starts the same 90 days`() {
        val leaving = user()
        val direct = write(leaving)
        val reported = write(leaving)
        val untouched = write(leaving)
        erase(leaving, eraseContent = false)
        clock.advance(Duration.ofDays(200))

        removeDirectly(direct)
        removeByReport(reported)
        val at = clock.instant()
        settle()

        advanceTo(at.plus(Duration.ofDays(89)))
        evidence.run()
        listOf(direct, reported).forEach(::assertKept)

        advanceTo(at.plus(Duration.ofDays(90).plusSeconds(1)))
        evidence.run()
        listOf(direct, reported).forEach(::assertErased)
        // Not removed: the account asked to keep it.
        assertEquals(listOf("Título que sai", "texto **que** sai", "texto que sai"), postText(untouched.post))
        assertEquals("comentário que sai", commentText(untouched.comment))
    }

    @Test
    fun `criterion 27 - nothing of an account that was not deleted is erased by this rule`() {
        val staying = user()
        val waiting = user()
        val leavingModerator = user(role = "MODERATOR")
        val kept = removedBothWays(staying) + removedBothWays(waiting)
        val deletedByAuthor = write(other)
        delete("posts", deletedByAuthor.post.toString(), other)
        // A removal a moderator who is leaving made, on an account that stays: its reason is not about them (AD-055).
        val removedByTheLeaving = write(staying)
        moderation.removePost(leavingModerator.sub, removedByTheLeaving.post, "motivo de quem saiu")
        moderation.removeComment(leavingModerator.sub, removedByTheLeaving.comment, "motivo de quem saiu")
        moderation.ban(moderator.sub, staying.sub, "motivo do banimento")
        erase(leavingModerator, eraseContent = true)
        clock.advance(Duration.ofDays(200))
        // Asked for and not yet due.
        ask(waiting, eraseContent = true)

        evidence.run()
        job.run()

        (kept + removedByTheLeaving).forEach(::assertKept)
        assertEquals("Título que sai", postText(deletedByAuthor.post).first())
        assertEquals("motivo do banimento", text("SELECT reason FROM moderation_action WHERE target_id = ?", staying.sub))
    }
}
