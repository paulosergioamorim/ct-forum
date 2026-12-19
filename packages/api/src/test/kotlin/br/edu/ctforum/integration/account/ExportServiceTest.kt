package br.edu.ctforum.integration.account

import br.edu.ctforum.account.internal.AccountExportResponse
import br.edu.ctforum.account.internal.ExportService
import br.edu.ctforum.account.internal.IdentityResponse
import br.edu.ctforum.attachment.internal.AttachmentServiceImpl
import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.content.comment.internal.CommentVoteService
import br.edu.ctforum.content.post.internal.PostVoteService
import br.edu.ctforum.course.internal.CourseServiceImpl
import br.edu.ctforum.moderation.internal.ModerationService
import br.edu.ctforum.moderation.internal.ReportOutcome
import br.edu.ctforum.moderation.internal.ReportQueueService
import br.edu.ctforum.moderation.internal.ReportReason
import br.edu.ctforum.moderation.internal.ReportService
import br.edu.ctforum.support.AttachmentFixture
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.ServiceNotificationFixture
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestUser
import jakarta.persistence.EntityManagerFactory
import org.hibernate.SessionFactory
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `ExportService.export` (plan lgpd criteria 1, 2 and 5). The files with a download url are in `ExportAttachmentServiceTest`. */
@IntegrationTest
@Import(TestJwtConfig::class)
class ExportServiceTest : ServiceNotificationFixture() {
    @Autowired
    lateinit var exports: ExportService

    @Autowired
    lateinit var postVotes: PostVoteService

    @Autowired
    lateinit var commentVotes: CommentVoteService

    @Autowired
    lateinit var attachmentService: AttachmentServiceImpl

    @Autowired
    lateinit var courses: CourseServiceImpl

    @Autowired
    lateinit var reports: ReportService

    @Autowired
    lateinit var queue: ReportQueueService

    @Autowired
    lateinit var moderation: ModerationService

    @Autowired
    lateinit var entityManagerFactory: EntityManagerFactory

    private val files by lazy { AttachmentFixture(attachmentService, jdbc) }

    private val identity = IdentityResponse("Ana Souza", "ana@uni.edu.br", "ana")

    private fun export(user: TestUser) = exports.export(user.sub, identity)

    private fun id(value: String) = UUID.fromString(value)

    private fun caseOf(target: UUID): UUID =
        requireNotNull(jdbc.queryForObject("SELECT id FROM report_case WHERE target_id = ?", UUID::class.java, target))

    /** One account with something in every section, and the other users who touched it. */
    private inner class Story {
        val ana = user()
        val bruno = user()
        val reporter = user()
        val moderator = user(role = "MODERATOR")

        val course = courses.create("Curso ${UUID.randomUUID()}").id

        init {
            profileService.updateMe(ana.sub, null, course, about = "sobre a Ana", bio = "# bio da Ana")
        }

        val active = id(publish(ana, title = "Post ativo", body = "texto do post ativo"))
        val deleted = id(publish(ana, title = "Post apagado", body = "texto que apaguei"))
        val removed = id(publish(ana, title = "Post removido", body = "texto removido"))

        val brunoPost = id(publish(bruno, title = "Post alheio", body = "texto alheio"))
        val brunoComment = id(comment(brunoPost.toString(), bruno, "comentário alheio"))

        val reply = id(comment(brunoPost.toString(), ana, "minha resposta", brunoComment.toString()))
        val deletedComment = id(comment(brunoPost.toString(), ana, "comentário que apaguei"))
        val removedComment = id(comment(brunoPost.toString(), ana, "comentário removido"))

        /** What notifies Ana: a reply to her post and a mention of her. */
        val replyToAna = id(comment(active.toString(), bruno, "resposta para você"))
        val mentionOfAna = id(publish(bruno, body = "olá @${ana.nickname}"))

        val file = files.pending(ana.sub).id

        init {
            change("posts", active.toString(), ana, "body" to "texto editado do post ativo")
            delete("posts", deleted.toString(), ana)
            delete("comments", deletedComment.toString(), ana)

            postVotes.vote(brunoPost, ana.sub, 1, isStaff = false)
            commentVotes.vote(brunoComment, ana.sub, -1, isStaff = false)
            postVotes.vote(active, bruno.sub, 1, isStaff = false)

            reports.reportPost(ana.sub, brunoPost, ReportReason.SPAM, "isto é propaganda")
            reports.reportComment(ana.sub, brunoComment, ReportReason.OTHER, null)

            reports.reportPost(reporter.sub, removed, ReportReason.SPAM, "detalhe de quem denunciou")
            queue.resolve(moderator.sub, caseOf(removed), ReportOutcome.ACTIONED, "motivo da remoção do post")
            moderation.removeComment(moderator.sub, removedComment, "motivo da remoção do comentário")
            moderation.ban(moderator.sub, ana.sub, "motivo do primeiro banimento")
            moderation.unban(moderator.sub, ana.sub)
            moderation.ban(moderator.sub, ana.sub, "motivo do segundo banimento")

            // What happens to someone else is not Ana's.
            moderation.removePost(moderator.sub, mentionOfAna, "motivo alheio")
            moderation.ban(moderator.sub, reporter.sub, "banimento alheio")
            settle()
        }
    }

    @Test
    fun `criterion 1 - the export carries the identity and the profile`() {
        val story = Story()

        val export = export(story.ana)

        assertEquals(identity, export.identity)
        val profile = assertNotNull(export.profile)
        assertEquals(story.ana.nickname, profile.nickname)
        assertEquals(story.course, profile.courseId)
        assertEquals("sobre a Ana", profile.about)
        assertEquals("# bio da Ana", profile.bio)
        assertNotNull(profile.createdAt)
        assertNotNull(profile.bannedAt)
    }

    @Test
    fun `criterion 1 - every post and comment is there with its text, state and dates, deleted and removed ones too`() {
        val story = Story()

        val export = export(story.ana)

        assertEquals(
            listOf(
                listOf(story.active, "Post ativo", "texto editado do post ativo", ContentStatus.ACTIVE),
                listOf(story.deleted, "Post apagado", "texto que apaguei", ContentStatus.DELETED_BY_AUTHOR),
                listOf(story.removed, "Post removido", "texto removido", ContentStatus.REMOVED_BY_MODERATOR),
            ),
            export.posts.map { listOf(it.id, it.title, it.body, it.status) },
        )
        assertEquals(id(categoryId), export.posts[0].categoryId)
        assertTrue(assertNotNull(export.posts[0].editedAt) > export.posts[0].createdAt)
        assertNull(export.posts[1].editedAt)
        assertEquals(
            listOf(
                listOf(story.reply, story.brunoPost, story.brunoComment, "minha resposta", ContentStatus.ACTIVE),
                listOf(story.deletedComment, story.brunoPost, null, "comentário que apaguei", ContentStatus.DELETED_BY_AUTHOR),
                listOf(story.removedComment, story.brunoPost, null, "comentário removido", ContentStatus.REMOVED_BY_MODERATOR),
            ),
            export.comments.map { listOf(it.id, it.postId, it.parentId, it.body, it.status) },
        )
    }

    @Test
    fun `criterion 1 - votes, files, reports made and notifications received are there`() {
        val story = Story()

        val export = export(story.ana)

        assertEquals(
            listOf(listOf("POST", story.brunoPost, 1), listOf("COMMENT", story.brunoComment, -1)),
            export.votes.map { listOf(it.targetType, it.targetId, it.value) },
        )
        assertEquals(
            listOf(listOf(story.file, "foto.png", "image/png", 64L, "PENDING")),
            export.attachments.map { listOf(it.id, it.fileName, it.contentType, it.size, it.status) },
        )
        assertEquals(
            listOf(
                listOf("POST", story.brunoPost, "SPAM", "isto é propaganda"),
                listOf("COMMENT", story.brunoComment, "OTHER", null),
            ),
            export.reports.map { listOf(it.targetType, it.targetId, it.reason, it.details) },
        )
        assertEquals(
            setOf(listOf("REPLY", "COMMENT", story.replyToAna), listOf("MENTION", "POST", story.mentionOfAna)),
            export.notifications
                .filter { it.type != "MODERATION" }
                .map { listOf(it.type, it.sourceType, it.sourceId) }
                .toSet(),
        )
        val decisions = export.notifications.filter { it.type == "MODERATION" }
        assertTrue(decisions.isNotEmpty() && decisions.all { it.moderationAction != null })
        assertEquals(2, export.notifications.size - decisions.size)
        assertTrue(export.notifications.all { it.readAt == null })
    }

    @Test
    fun `criterion 1 - a notification that was read says when`() {
        val story = Story()
        notificationService.markAllRead(story.ana.sub)

        assertTrue(export(story.ana).notifications.all { it.readAt != null })
    }

    @Test
    fun `criterion 1 - every ban, unban and removal suffered is there with its reason, and nobody else's`() {
        val story = Story()

        assertEquals(
            listOf(
                listOf("REMOVE_POST", story.removed, "motivo da remoção do post"),
                listOf("REMOVE_COMMENT", story.removedComment, "motivo da remoção do comentário"),
                listOf("BAN", null, "motivo do primeiro banimento"),
                listOf("UNBAN", null, null),
                listOf("BAN", null, "motivo do segundo banimento"),
            ),
            export(story.ana).moderationActions.map { listOf(it.action, it.targetId, it.reason) },
        )
        // What a moderator did to others is not something they suffered.
        assertEquals(emptyList(), export(story.moderator).moderationActions)
    }

    @Test
    fun `criterion 1 - a user who never wrote gets empty lists, with a profile or without one`() {
        val quiet = user()
        val unknown = TestUser(UUID.randomUUID(), "", "")

        assertEquals(quiet.nickname, export(quiet).profile?.nickname)
        assertNull(export(unknown).profile)
        listOf(export(quiet), export(unknown)).forEach { assertEquals(List(7) { 0 }, sizes(it)) }
        assertEquals(0, count("SELECT count(*) FROM user_profile WHERE sub = ?", unknown.sub))
    }

    private fun sizes(export: AccountExportResponse) =
        listOf(
            export.posts,
            export.comments,
            export.votes,
            export.attachments,
            export.reports,
            export.notifications,
            export.moderationActions,
        ).map { it.size }

    @Test
    fun `criterion 2 - no id or nickname of another user is anywhere in the export`() {
        val story = Story()

        val export = export(story.ana)
        val json = mapper.writeValueAsString(export).lowercase()

        // Not vacuous: what the others caused is in the export.
        assertEquals(listOf(3, 3, 2, 1, 2, 7, 5), sizes(export))
        assertTrue(story.ana.nickname.lowercase() in json)
        listOf(story.bruno, story.reporter, story.moderator).forEach { other ->
            assertTrue(other.sub.toString() !in json, "id of ${other.nickname}")
            assertTrue(other.sub.toString().replace("-", "") !in json, "id of ${other.nickname} without dashes")
            assertTrue(other.nickname.lowercase() !in json, "nickname ${other.nickname}")
        }
        assertTrue("detalhe de quem denunciou" !in json)
    }

    /** A user with [items] of everything the export lists. */
    private fun writer(
        items: Int,
        other: TestUser,
        moderator: TestUser,
    ): TestUser {
        val writer = user()
        repeat(items) {
            val post = id(publish(writer))
            val theirs = id(publish(other))
            val comment = id(comment(theirs.toString(), writer))
            val removedPost = id(publish(writer))
            val removedComment = id(comment(theirs.toString(), writer))
            comment(post.toString(), other)
            postVotes.vote(theirs, writer.sub, 1, isStaff = false)
            commentVotes.vote(id(comment(theirs.toString(), other)), writer.sub, 1, isStaff = false)
            files.pending(writer.sub)
            reports.reportPost(writer.sub, theirs, ReportReason.SPAM, null)
            reports.reportComment(other.sub, comment, ReportReason.SPAM, null)
            moderation.removePost(moderator.sub, removedPost, "motivo")
            moderation.removeComment(moderator.sub, removedComment, "motivo")
        }
        settle()
        return writer
    }

    @Test
    fun `criterion 5 - an export of many items costs the same statements as one of a single item or of none`() {
        val other = user()
        val moderator = user(role = "MODERATOR")
        val none = user()
        val one = writer(1, other, moderator)
        val many = writer(6, other, moderator)
        val stats = entityManagerFactory.unwrap(SessionFactory::class.java).statistics
        stats.isStatisticsEnabled = true

        fun statements(user: TestUser): Pair<List<Int>, Long> {
            stats.clear()
            val export = export(user)
            return sizes(export) to stats.prepareStatementCount
        }
        val (noItems, forNone) = statements(none)
        val (oneItem, forOne) = statements(one)
        val (manyItems, forMany) = statements(many)

        assertEquals(List(7) { 0 }, noItems)
        assertEquals(listOf(2, 2, 2, 1, 1, 3, 2), oneItem)
        assertEquals(listOf(12, 12, 12, 6, 6, 18, 12), manyItems)
        // profile, posts, comments, post votes, comment votes, files, reports, actions, notifications, the two email switches
        assertEquals(11, forNone)
        assertEquals(11, forOne)
        assertEquals(11, forMany)
    }
}
