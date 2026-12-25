package br.edu.ctforum.notification.internal

import br.edu.ctforum.content.CommentEdited
import br.edu.ctforum.content.CommentPublished
import br.edu.ctforum.content.PostEdited
import br.edu.ctforum.content.PostPublished
import br.edu.ctforum.moderation.CommentRemovedByModerator
import br.edu.ctforum.moderation.PostRemovedByModerator
import br.edu.ctforum.moderation.UserBanned
import br.edu.ctforum.moderation.UserUnbanned
import br.edu.ctforum.notification.core.ModerationKind
import br.edu.ctforum.notification.core.NotificationPolicy
import br.edu.ctforum.notification.core.NotificationService
import br.edu.ctforum.notification.core.NotificationSource
import br.edu.ctforum.notification.core.SourceType
import org.springframework.modulith.events.ApplicationModuleListener
import org.springframework.stereotype.Component

/**
 * Consumes what `content` publishes, after its transaction committed and on another thread (AD-035, AD-036). A failure
 * here does not reach the publisher: the publication stays in the registry and is sent again, so every method must be
 * safe to run twice. The registry stores each method by its class and signature: renaming or moving one strands its
 * pending publications unless a migration rewrites them (V28).
 */
@Component
class NotificationListener(
    private val notifications: NotificationService,
) {
    @ApplicationModuleListener
    fun on(event: PostPublished) =
        notifications.record(
            NotificationPolicy.recipientsOfPost(event.authorSub, event.mentionedSubs),
            NotificationSource(event.authorSub, SourceType.POST, event.postId, event.postId, event.occurredAt),
        )

    @ApplicationModuleListener
    fun on(event: CommentPublished) =
        notifications.record(
            NotificationPolicy.recipientsOfComment(event.authorSub, event.repliedToSub, event.mentionedSubs),
            NotificationSource(event.authorSub, SourceType.COMMENT, event.commentId, event.postId, event.occurredAt),
        )

    @ApplicationModuleListener
    fun on(event: PostEdited) =
        notifications.record(
            NotificationPolicy.recipientsOfPost(event.authorSub, event.mentionedSubs),
            NotificationSource(event.authorSub, SourceType.POST, event.postId, event.postId, event.occurredAt),
        )

    @ApplicationModuleListener
    fun on(event: CommentEdited) =
        notifications.record(
            NotificationPolicy.recipientsOfCommentEdit(event.authorSub, event.repliedToSub, event.mentionedSubs),
            NotificationSource(event.authorSub, SourceType.COMMENT, event.commentId, event.postId, event.occurredAt),
        )

    @ApplicationModuleListener
    fun on(event: PostRemovedByModerator) =
        notifications.recordModeration(event.authorSub, ModerationKind.REMOVE_POST, event.actionId, event.postId, event.occurredAt)

    @ApplicationModuleListener
    fun on(event: CommentRemovedByModerator) =
        notifications.recordModeration(event.authorSub, ModerationKind.REMOVE_COMMENT, event.actionId, event.postId, event.occurredAt)

    @ApplicationModuleListener
    fun on(event: UserBanned) = notifications.recordModeration(event.subjectSub, ModerationKind.BAN, event.actionId, null, event.occurredAt)

    @ApplicationModuleListener
    fun on(event: UserUnbanned) =
        notifications.recordModeration(event.subjectSub, ModerationKind.UNBAN, event.actionId, null, event.occurredAt)
}
