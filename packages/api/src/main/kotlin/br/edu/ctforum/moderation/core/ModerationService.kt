package br.edu.ctforum.moderation.core

import br.edu.ctforum.content.comment.core.CommentService
import br.edu.ctforum.content.post.core.PostService
import br.edu.ctforum.moderation.CommentRemovedByModerator
import br.edu.ctforum.moderation.PostRemovedByModerator
import br.edu.ctforum.moderation.UserBanned
import br.edu.ctforum.moderation.UserUnbanned
import br.edu.ctforum.moderation.persistence.ModerationAction
import br.edu.ctforum.moderation.persistence.ModerationActionRepository
import br.edu.ctforum.profile.core.ProfileService
import br.edu.ctforum.shared.events.DomainEvents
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
    private val events: DomainEvents,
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
        events.publish(UserBanned(action.getId(), targetSub, action.createdAt))
    }

    @Transactional
    fun unban(
        actorSub: UUID,
        targetSub: UUID,
    ) {
        if (!profiles.unban(targetSub)) return
        val action = record(actorSub, ActionType.UNBAN, TargetType.USER, targetSub, null)
        events.publish(UserUnbanned(action.getId(), targetSub, action.createdAt))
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
        val authorSub = posts.targets(listOf(postId)).getValue(postId).authorSub
        events.publish(PostRemovedByModerator(action.getId(), postId, authorSub, action.createdAt))
    }

    @Transactional
    fun removeComment(
        actorSub: UUID,
        commentId: UUID,
        reason: String,
    ) {
        comments.removeByModerator(commentId)
        val action = record(actorSub, ActionType.REMOVE_COMMENT, TargetType.COMMENT, commentId, reason)
        val target = comments.targets(listOf(commentId)).getValue(commentId)
        events.publish(CommentRemovedByModerator(action.getId(), commentId, target.postId, target.authorSub, action.createdAt))
    }

    private fun record(
        actorSub: UUID,
        action: ActionType,
        targetType: TargetType,
        targetId: UUID,
        reason: String?,
    ): ModerationAction = actions.save(ModerationAction(actorSub, action, targetType, targetId, reason, clock.instant()))
}
