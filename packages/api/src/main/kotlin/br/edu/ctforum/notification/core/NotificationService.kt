package br.edu.ctforum.notification.core

import br.edu.ctforum.email.core.EmailOutbox
import br.edu.ctforum.email.core.EmailType
import br.edu.ctforum.notification.persistence.ContentNotification
import br.edu.ctforum.notification.persistence.ModerationNotification
import br.edu.ctforum.notification.persistence.Notification
import br.edu.ctforum.notification.persistence.NotificationRepository
import br.edu.ctforum.profile.core.ProfileService
import br.edu.ctforum.shared.error.ApiException
import br.edu.ctforum.shared.paging.Cursor
import br.edu.ctforum.shared.paging.CursorPage
import br.edu.ctforum.shared.paging.limitOf
import br.edu.ctforum.shared.paging.nextCursor
import org.springframework.data.domain.PageRequest
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.util.UUID

/**
 * The post or comment a notification is about, with all its email says: this slice never reads content.
 * [actorNickname] is null when the actor has no profile, and then nobody is emailed. [excerpt] is plain text, already
 * cut. [replyTo] is what a comment answers, null for a post.
 */
data class NotificationSource(
    val actorSub: UUID,
    val actorNickname: String?,
    val type: SourceType,
    val id: UUID,
    val postId: UUID,
    val excerpt: String,
    val replyTo: ReplyTarget?,
    val occurredAt: Instant,
)

/** Writes the notifications in the transaction of what causes them, lists them as they are stored and marks them read. */
@Service
class NotificationService(
    private val notifications: NotificationRepository,
    private val profiles: ProfileService,
    private val clock: Clock,
    private val cursors: Cursor,
    private val outbox: EmailOutbox,
    private val web: WebProperties,
) {
    /**
     * One notification per recipient and source; a recipient who already has one for this source keeps it as it is,
     * and the mentions of one source are capped ([NotificationPolicy.admitForContent]). The lock makes the count hold
     * when two edits of the same content run at once. Each new row stores one email. It joins the caller's transaction,
     * so what it writes and what caused it are kept or undone together.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun record(
        recipients: List<Recipient>,
        source: NotificationSource,
    ) {
        if (recipients.isEmpty()) return
        // An account may be deleted while someone writes to it (plan lgpd criterion 22).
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

    /**
     * One notice for [recipientSub] about a decision of a moderator; none for a deleted account (criterion S2.6). It has
     * a [postId] and a [postTitle] when the decision is about content. It joins the caller's transaction, like [record].
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun recordModeration(
        recipientSub: UUID,
        kind: ModerationKind,
        actionId: UUID,
        postId: UUID?,
        postTitle: String?,
        occurredAt: Instant,
    ) {
        val recipient = profiles.findDtos(setOf(recipientSub))[recipientSub]
        if (recipient?.deleted == true) return
        val inserted = notifications.insertModerationIfAbsent(recipientSub, actionId, postId, kind.name, occurredAt)
        if (inserted.isEmpty()) return
        val link = postId?.let { NotificationEmailPolicy.linkToPost(web.url, it) }
        val message = NotificationEmailPolicy.moderationMessage(kind, postTitle, link)
        // No actor: the text names no moderator, and the erasure of the moderator must not delete a notice owed to the user.
        outbox.store(recipientSub, null, EmailType.MODERATION, message)
    }

    private fun email(
        recipients: List<Recipient>,
        source: NotificationSource,
    ) {
        val nickname = source.actorNickname ?: return
        val link = NotificationEmailPolicy.linkToPost(web.url, source.postId)
        recipients.forEach {
            val message = NotificationEmailPolicy.message(it.type, source.replyTo, nickname, source.excerpt, link)
            outbox.store(it.sub, source.actorSub, emailType(it.type), message)
        }
    }

    private fun emailType(type: NotificationType): EmailType =
        when (type) {
            NotificationType.REPLY -> EmailType.REPLY
            NotificationType.MENTION -> EmailType.MENTION
            NotificationType.MODERATION -> EmailType.MODERATION
        }

    /** The caller's notifications, newest first, only the unread ones when [unread]. One statement. */
    @Transactional(readOnly = true)
    fun list(
        recipientSub: UUID,
        cursor: String?,
        limit: Int?,
        unread: Boolean = false,
    ): CursorPage<NotificationDto> {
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
        return CursorPage(found.content.map { it.toDto() }, nextCursor)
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

    private fun Notification.toDto() =
        NotificationDto(
            id = id,
            type = type,
            sourceType = sourceType,
            sourceId = sourceId,
            postId = postId,
            actorSub = (this as? ContentNotification)?.actorSub,
            createdAt = createdAt,
            read = readAt != null,
            moderationAction = (this as? ModerationNotification)?.moderationAction,
        )

    private companion object {
        /** Sorts after every UUID, so "before START" is "from the newest". */
        val START: UUID = UUID(-1L, -1L)
    }
}

enum class NotificationCursor { NOTIFICATIONS }

enum class ReplyTarget { POST, COMMENT }

/**
 * A notification as it is stored: what it is about is only named. [actorSub] is null for a `MODERATION` one, the only
 * kind with a [moderationAction].
 */
data class NotificationDto(
    val id: UUID,
    val type: NotificationType,
    val sourceType: SourceType,
    val sourceId: UUID,
    val postId: UUID?,
    val actorSub: UUID?,
    val createdAt: Instant,
    val read: Boolean,
    val moderationAction: ModerationKind?,
)

data class UnreadCountResponse(
    val count: Long,
)
