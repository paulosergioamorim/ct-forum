package br.edu.ctforum.inbox.core

import br.edu.ctforum.content.comment.core.CommentService
import br.edu.ctforum.content.core.Authors
import br.edu.ctforum.content.core.ContentPolicy
import br.edu.ctforum.content.core.ContentTargetDto
import br.edu.ctforum.content.post.core.PostService
import br.edu.ctforum.notification.core.NotificationDto
import br.edu.ctforum.notification.core.NotificationService
import br.edu.ctforum.notification.core.NotificationType
import br.edu.ctforum.notification.core.ReplyTarget
import br.edu.ctforum.notification.core.SourceType
import br.edu.ctforum.shared.markdown.Markdown
import br.edu.ctforum.shared.paging.CursorPage
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** The notifications of a user as they are shown, joined with the posts, comments and authors they are about. */
@Service
class InboxService(
    private val notifications: NotificationService,
    private val posts: PostService,
    private val comments: CommentService,
    private val authorsOf: Authors,
    private val markdown: Markdown,
    private val policy: ContentPolicy,
) {
    /**
     * The caller's notifications, newest first, only the unread ones when [unread] (criteria 1 and 2). Reads: the page,
     * one batch of posts, one of comments and one of actors, whatever the page size (criterion 8).
     */
    @Transactional(readOnly = true)
    fun list(
        recipientSub: UUID,
        cursor: String?,
        limit: Int?,
        unread: Boolean = false,
    ): CursorPage<NotificationResponse> {
        val page = notifications.list(recipientSub, cursor, limit, unread)
        return CursorPage(toResponses(page.items), page.nextCursor)
    }

    private fun toResponses(items: List<NotificationDto>): List<NotificationResponse> {
        val (moderation, content) = items.partition { it.type == NotificationType.MODERATION }
        val responses = (contentResponses(content) + moderationResponses(moderation)).associateBy { it.id }
        return items.map { responses.getValue(it.id) }
    }

    private fun contentResponses(items: List<NotificationDto>): List<NotificationResponse> {
        val ids = items.groupBy({ it.sourceType }, { it.sourceId })
        val targets: Map<SourceType, Map<UUID, ContentTargetDto>> =
            mapOf(
                SourceType.POST to posts.targets(ids[SourceType.POST].orEmpty()),
                SourceType.COMMENT to comments.targets(ids[SourceType.COMMENT].orEmpty()),
            )
        val actors = authorsOf.of(items.mapNotNull { it.actorSub }.toSet())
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
                read = it.read,
            )
        }
    }

    /** A moderation notice never names the moderator or the reason: it has an action, and the title of the post it is about. */
    private fun moderationResponses(items: List<NotificationDto>): List<NotificationResponse> {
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
                read = it.read,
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
}
