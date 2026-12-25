package br.edu.ctforum.notification.core

import br.edu.ctforum.content.comment.core.CommentService
import br.edu.ctforum.content.core.AuthorResponse
import br.edu.ctforum.content.core.Authors
import br.edu.ctforum.content.core.ContentPolicy
import br.edu.ctforum.content.core.ContentStatus
import br.edu.ctforum.content.core.ContentTargetDto
import br.edu.ctforum.content.post.core.PostService
import br.edu.ctforum.email.core.EmailMessage
import br.edu.ctforum.email.core.EmailSender
import br.edu.ctforum.email.core.EmailType
import br.edu.ctforum.notification.persistence.ContentNotification
import br.edu.ctforum.notification.persistence.ModerationNotification
import br.edu.ctforum.notification.persistence.Notification
import br.edu.ctforum.notification.persistence.NotificationRepository
import br.edu.ctforum.profile.core.ProfileService
import br.edu.ctforum.shared.error.ApiException
import br.edu.ctforum.shared.markdown.Markdown
import br.edu.ctforum.shared.paging.Cursor
import br.edu.ctforum.shared.paging.CursorPage
import br.edu.ctforum.shared.paging.limitOf
import br.edu.ctforum.shared.paging.nextCursor
import org.springframework.data.domain.PageRequest
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.util.UUID

data class NotificationSource(
    val actorSub: UUID,
    val type: SourceType,
    val id: UUID,
    val postId: UUID,
    val occurredAt: Instant,
)

@Service
class NotificationService(
    private val notifications: NotificationRepository,
    private val posts: PostService,
    private val comments: CommentService,
    private val profiles: ProfileService,
    private val authorsOf: Authors,
    private val clock: Clock,
    private val cursors: Cursor,
    private val markdown: Markdown,
    private val policy: ContentPolicy,
    private val emails: EmailSender,
    private val web: WebProperties,
) {
    /**
     * One notification per recipient and source; a recipient who already has one for this source keeps it as it is,
     * and the mentions of one source are capped ([NotificationPolicy.admitForContent]). The lock makes the count hold when two
     * edits of the same content are consumed at once. Each new row is emailed in the same transaction, so a send that
     * throws rolls the rows back and the retry sends again (plan email-notifications criterion S1.6).
     */
    @Transactional
    fun record(
        recipients: List<Recipient>,
        source: NotificationSource,
    ) {
        if (recipients.isEmpty()) return
        // An event may be consumed after an account in it was deleted (plan lgpd criterion 22).
        val users = profiles.findDtos(recipients.map { it.sub }.toSet() + source.actorSub)
        val reachable =
            NotificationPolicy.reachable(
                recipients,
                source.actorSub,
                users.values
                    .filter { it.deleted }
                    .map { it.sub }
                    .toSet(),
            )
        if (reachable.isEmpty()) return
        notifications.lockSource(source.id)
        val alreadyTold = notifications.findBySourceTypeAndSourceId(source.type, source.id).associate { it.recipientSub to it.type }
        val admitted = NotificationPolicy.admitForContent(reachable, alreadyTold)
        if (admitted.isEmpty()) return
        val inserted =
            notifications.insertAllIfAbsent(
                admitted.map { it.sub }.toTypedArray(),
                admitted.map { it.type.name }.toTypedArray(),
                source.actorSub,
                source.type.name,
                source.id,
                source.postId,
                source.occurredAt,
            )
        email(admitted.filter { it.sub in inserted }, source)
    }

    /** One notice for [recipientSub] about a decision of a moderator; none for a deleted account (criterion S2.6). */
    @Transactional
    fun recordModeration(
        recipientSub: UUID,
        kind: ModerationKind,
        actionId: UUID,
        postId: UUID?,
        occurredAt: Instant,
    ) {
        val recipient = profiles.findDtos(setOf(recipientSub))[recipientSub]
        if (recipient?.deleted == true) return
        val inserted = notifications.insertModerationIfAbsent(recipientSub, actionId, postId, kind.name, occurredAt)
        if (inserted.isEmpty()) return
        emails.send(recipientSub, EmailType.MODERATION, moderationEmail(kind, postId))
    }

    private fun moderationEmail(
        kind: ModerationKind,
        postId: UUID?,
    ): EmailMessage {
        val title = postId?.let { posts.targets(listOf(it))[it]?.postTitle }
        val link = postId?.let { NotificationEmailPolicy.linkToPost(web.url, it) }
        return NotificationEmailPolicy.moderationMessage(kind, title, link)
    }

    private fun email(
        recipients: List<Recipient>,
        source: NotificationSource,
    ) {
        if (recipients.isEmpty()) return
        val target = contentTarget(source) ?: return
        val actor = authorsOf.of(setOf(source.actorSub))[source.actorSub] ?: return
        if (!policy.isVisible(target.status)) return
        val excerpt = markdown.preview(target.preview.orEmpty())
        val link = NotificationEmailPolicy.linkToPost(web.url, source.postId)
        recipients.forEach {
            val message = NotificationEmailPolicy.message(it.type, replyTo(it.type, target), actor.nickname, excerpt, link)
            emails.send(it.sub, emailType(it.type), message)
        }
    }

    private fun contentTarget(source: NotificationSource): ContentTargetDto? =
        when (source.type) {
            SourceType.POST -> posts.targets(listOf(source.id))[source.id]
            SourceType.COMMENT -> comments.targets(listOf(source.id))[source.id]
            SourceType.MODERATION_ACTION -> null
        }

    private fun emailType(type: NotificationType): EmailType =
        when (type) {
            NotificationType.REPLY -> EmailType.REPLY
            NotificationType.MENTION -> EmailType.MENTION
            NotificationType.MODERATION -> EmailType.MODERATION
        }

    /**
     * The caller's notifications, newest first, only the unread ones when [unread] (criteria 1 and 2). Reads: the page, one batch of posts, one of comments and
     * one of actors, whatever the page size (criterion 8).
     */
    @Transactional(readOnly = true)
    fun list(
        recipientSub: UUID,
        cursor: String?,
        limit: Int?,
        unread: Boolean = false,
    ): CursorPage<NotificationResponse> {
        val size = limitOf(limit)
        val before = cursor?.let { cursors.decode(it, NotificationCursor.NOTIFICATIONS, values = 0).id } ?: START
        val page = PageRequest.ofSize(size)
        val found =
            if (unread) {
                notifications.findByRecipientSubAndReadAtIsNullAndIdLessThanOrderByIdDesc(recipientSub, before, page)
            } else {
                notifications.findByRecipientSubAndIdLessThanOrderByIdDesc(recipientSub, before, page)
            }
        val nextCursor = found.nextCursor { cursors.encode(NotificationCursor.NOTIFICATIONS, it.id) }
        return CursorPage(toResponses(found.content), nextCursor)
    }

    /** Every unread one counts, whatever the state of its source (criterion 28). */
    @Transactional(readOnly = true)
    fun unreadCount(recipientSub: UUID): UnreadCountResponse =
        UnreadCountResponse(notifications.countByRecipientSubAndReadAtIsNull(recipientSub))

    /** Another user's notification is as good as absent (criterion 30); reading twice changes nothing (criterion 29). */
    @Transactional
    fun markRead(
        recipientSub: UUID,
        id: UUID,
    ) {
        if (notifications.markRead(id, recipientSub, clock.instant()) == 1) return
        if (!notifications.existsByIdAndRecipientSub(id, recipientSub)) {
            throw ApiException(HttpStatus.NOT_FOUND, "notification_not_found", "Notification not found.")
        }
    }

    @Transactional
    fun markAllRead(recipientSub: UUID) {
        notifications.markAllRead(recipientSub, clock.instant())
    }

    private fun toResponses(items: List<Notification>): List<NotificationResponse> {
        val content = contentResponses(items.filterIsInstance<ContentNotification>()).associateBy { it.id }
        val moderation = moderationResponses(items.filterIsInstance<ModerationNotification>()).associateBy { it.id }
        return items.map { content[it.id] ?: moderation.getValue(it.id) }
    }

    private fun contentResponses(items: List<ContentNotification>): List<NotificationResponse> {
        val ids = items.groupBy({ it.sourceType }, { it.sourceId })
        val targets: Map<SourceType, Map<UUID, ContentTargetDto>> =
            mapOf(
                SourceType.POST to posts.targets(ids[SourceType.POST].orEmpty()),
                SourceType.COMMENT to comments.targets(ids[SourceType.COMMENT].orEmpty()),
            )
        val actors = authorsOf.of(items.map { it.actorSub }.toSet())
        return items.map {
            val target = requireNotNull(targets.getValue(it.sourceType)[it.sourceId]) { "notification ${it.id} has no source" }
            val visible = policy.isVisible(target.status)
            NotificationResponse(
                id = it.id,
                type = it.type,
                sourceType = it.sourceType,
                sourceId = it.sourceId,
                postId = it.postId,
                actor = actors[it.actorSub]?.takeIf { visible },
                preview = target.preview?.let(markdown::preview),
                replyTo = replyTo(it.type, target),
                status = target.status,
                createdAt = it.createdAt,
                read = it.readAt != null,
            )
        }
    }

    /** A moderation notice never names the moderator or the reason: it has an action, and the title of the post it is about. */
    private fun moderationResponses(items: List<ModerationNotification>): List<NotificationResponse> {
        val titles = posts.targets(items.mapNotNull { it.postId }).mapValues { it.value.postTitle }
        return items.map {
            NotificationResponse(
                id = it.id,
                type = it.type,
                sourceType = it.sourceType,
                sourceId = it.sourceId,
                postId = it.postId,
                actor = null,
                preview = null,
                replyTo = null,
                status = null,
                createdAt = it.createdAt,
                read = it.readAt != null,
                moderationAction = it.moderationAction,
                contentTitle = it.postId?.let(titles::get),
            )
        }
    }

    /** What a reply answers: the comment it hangs from, or else the post. A mention answers nothing. */
    private fun replyTo(
        type: NotificationType,
        target: ContentTargetDto,
    ): ReplyTarget? =
        when {
            type != NotificationType.REPLY -> null
            target.parentCommentId != null -> ReplyTarget.COMMENT
            else -> ReplyTarget.POST
        }

    private companion object {
        /** Sorts after every UUID, so "before START" is "from the newest". */
        val START: UUID = UUID(-1L, -1L)
    }
}

enum class NotificationCursor { NOTIFICATIONS }

enum class ReplyTarget { POST, COMMENT }

/**
 * `actor` and `preview` are null once the source is not `ACTIVE` (criterion 7). A `MODERATION` item has no actor, no
 * preview, no status and no reply target; `moderationAction` says what was decided and `contentTitle` is the title of the
 * post it is about, null for a ban and an unban.
 */
data class NotificationResponse(
    val id: UUID,
    val type: NotificationType,
    val sourceType: SourceType,
    val sourceId: UUID,
    val postId: UUID?,
    val actor: AuthorResponse?,
    val preview: String?,
    val replyTo: ReplyTarget?,
    val status: ContentStatus?,
    val createdAt: Instant,
    val read: Boolean,
    val moderationAction: ModerationKind? = null,
    val contentTitle: String? = null,
)

data class UnreadCountResponse(
    val count: Long,
)
