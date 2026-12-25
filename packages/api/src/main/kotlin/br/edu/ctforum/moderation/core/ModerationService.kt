package br.edu.ctforum.moderation.core

import br.edu.ctforum.content.comment.core.CommentService
import br.edu.ctforum.content.post.core.PostService
import br.edu.ctforum.moderation.persistence.ModerationAction
import br.edu.ctforum.moderation.persistence.ModerationActionRepository
import br.edu.ctforum.notification.core.ModerationKind
import br.edu.ctforum.notification.core.NotificationService
import br.edu.ctforum.profile.core.ProfileService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

@Service
class ModerationService(
    private val profiles: ProfileService,
    private val posts: PostService,
    private val comments: CommentService,
    private val actions: ModerationActionRepository,
    private val clock: Clock,
    private val notifications: NotificationService,
) {
    /** Bans the user and records who and why; banning an already banned user changes and records nothing. */
    @Transactional
    fun ban(
        actorSub: UUID,
        targetSub: UUID,
        reason: String,
    ) {
        ModerationPolicy.checkCanBan(actorSub, targetSub)
        if (!profiles.ban(targetSub)) return
        val action = record(actorSub, ActionType.BAN, TargetType.USER, targetSub, reason)
        notifications.recordModeration(targetSub, ModerationKind.BAN, action.getId(), null, null, action.createdAt)
    }

    @Transactional
    fun unban(
        actorSub: UUID,
        targetSub: UUID,
    ) {
        if (!profiles.unban(targetSub)) return
        val action = record(actorSub, ActionType.UNBAN, TargetType.USER, targetSub, null)
        notifications.recordModeration(targetSub, ModerationKind.UNBAN, action.getId(), null, null, action.createdAt)
    }

    /** Removes the post and records who and why in the same transaction; nothing is recorded when the removal fails. */
    @Transactional
    fun removePost(
        actorSub: UUID,
        postId: UUID,
        reason: String,
    ) {
        posts.removeByModerator(postId)
        val action = record(actorSub, ActionType.REMOVE_POST, TargetType.POST, postId, reason)
        val post = posts.targets(listOf(postId)).getValue(postId)
        notifications.recordModeration(
            post.authorSub,
            ModerationKind.REMOVE_POST,
            action.getId(),
            postId,
            post.postTitle,
            action.createdAt,
        )
    }

    @Transactional
    fun removeComment(
        actorSub: UUID,
        commentId: UUID,
        reason: String,
    ) {
        comments.removeByModerator(commentId)
        val action = record(actorSub, ActionType.REMOVE_COMMENT, TargetType.COMMENT, commentId, reason)
        val comment = comments.targets(listOf(commentId)).getValue(commentId)
        val post = posts.targets(listOf(comment.postId)).getValue(comment.postId)
        notifications.recordModeration(
            comment.authorSub,
            ModerationKind.REMOVE_COMMENT,
            action.getId(),
            comment.postId,
            post.postTitle,
            action.createdAt,
        )
    }

    private fun record(
        actorSub: UUID,
        action: ActionType,
        targetType: TargetType,
        targetId: UUID,
        reason: String?,
    ): ModerationAction = actions.save(ModerationAction(actorSub, action, targetType, targetId, reason, clock.instant()))
}
