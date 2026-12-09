package br.edu.ctforum.notification.internal

import br.edu.ctforum.content.AuthorResponse
import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.content.ContentTargetDto
import br.edu.ctforum.content.Markdown
import br.edu.ctforum.content.comment.CommentService
import br.edu.ctforum.content.post.PostService
import br.edu.ctforum.profile.ProfileService
import br.edu.ctforum.shared.ApiException
import br.edu.ctforum.shared.Cursor
import org.springframework.data.domain.PageRequest
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.util.UUID

/** The content a batch of notifications is about, and who acted. */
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
    private val clock: Clock,
    private val cursors: Cursor,
    private val markdown: Markdown,
) {
    /**
     * One notification per recipient and source; a recipient who already has one for this source keeps it as it is,
     * and the mentions of one source are capped ([NotificationPolicy.admitForContent]). The lock makes the count hold when two
     * edits of the same content are consumed at once.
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
        notifications.insertAllIfAbsent(
            admitted.map { it.sub }.toTypedArray(),
            admitted.map { it.type.name }.toTypedArray(),
            source.actorSub,
            source.type.name,
            source.id,
            source.postId,
            source.occurredAt,
        )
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
    ): NotificationPage {
        val size = limit ?: DEFAULT_LIMIT
        if (size !in 1..MAX_LIMIT) {
            throw ApiException(HttpStatus.BAD_REQUEST, "validation_failed", "limit must be between 1 and $MAX_LIMIT.")
        }
        val before = cursor?.let { cursors.decode(it, NotificationCursor.NOTIFICATIONS, values = 0).id } ?: START
        val page = PageRequest.ofSize(size + 1)
        val found =
            if (unread) {
                notifications.findByRecipientSubAndReadAtIsNullAndIdLessThanOrderByIdDesc(recipientSub, before, page)
            } else {
                notifications.findByRecipientSubAndIdLessThanOrderByIdDesc(recipientSub, before, page)
            }
        val items = found.take(size)
        return NotificationPage(
            toResponses(items),
            if (found.size >
                size
            ) {
                cursors.encode(NotificationCursor.NOTIFICATIONS, items.last().id)
            } else {
                null
            },
        )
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
        val ids = items.groupBy({ it.sourceType }, { it.sourceId })
        val targets: Map<SourceType, Map<UUID, ContentTargetDto>> =
            mapOf(
                SourceType.POST to posts.targets(ids[SourceType.POST].orEmpty()),
                SourceType.COMMENT to comments.targets(ids[SourceType.COMMENT].orEmpty()),
            )
        val actors = profiles.findDtos(items.map { it.actorSub }.toSet())
        return items.map {
            val target = requireNotNull(targets.getValue(it.sourceType)[it.sourceId]) { "notification ${it.id} has no source" }
            val visible = target.status == ContentStatus.ACTIVE
            NotificationResponse(
                id = it.id,
                type = it.type,
                sourceType = it.sourceType,
                sourceId = it.sourceId,
                postId = it.postId,
                actor = actors[it.actorSub]?.takeIf { visible }?.let { a -> AuthorResponse(a.sub, a.nickname) },
                preview = target.preview?.let(markdown::preview),
                replyTo = replyTo(it.type, target),
                status = target.status,
                createdAt = it.createdAt,
                read = it.readAt != null,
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
        const val DEFAULT_LIMIT = 20
        const val MAX_LIMIT = 50

        /** Sorts after every UUID, so "before START" is "from the newest". */
        val START: UUID = UUID(-1L, -1L)
    }
}

/** The kind of the cursor of the notifications of a user. */
enum class NotificationCursor { NOTIFICATIONS, }

/** What a `REPLY` answers. */
enum class ReplyTarget { POST, COMMENT }

/** `actor` and `preview` are null once the source is not `ACTIVE` (criterion 7). */
data class NotificationResponse(
    val id: UUID,
    val type: NotificationType,
    val sourceType: SourceType,
    val sourceId: UUID,
    val postId: UUID,
    val actor: AuthorResponse?,
    val preview: String?,
    val replyTo: ReplyTarget?,
    val status: ContentStatus,
    val createdAt: Instant,
    val read: Boolean,
)

/** [nextCursor] is null on the last page. */
data class NotificationPage(
    val items: List<NotificationResponse>,
    val nextCursor: String?,
)

data class UnreadCountResponse(
    val count: Long,
)
