package br.edu.ctforum.moderation.internal

import br.edu.ctforum.content.comment.CommentService
import br.edu.ctforum.content.post.PostService
import br.edu.ctforum.profile.ProfileService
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
) {
    /** Bans the user and records who and why; banning an already banned user changes and records nothing. */
    @Transactional
    fun ban(
        actorSub: UUID,
        targetSub: UUID,
        reason: String,
    ) {
        ModerationPolicy.checkCanBan(actorSub, targetSub)
        if (profiles.ban(targetSub)) record(actorSub, ActionType.BAN, TargetType.USER, targetSub, reason)
    }

    @Transactional
    fun unban(
        actorSub: UUID,
        targetSub: UUID,
    ) {
        if (profiles.unban(targetSub)) record(actorSub, ActionType.UNBAN, TargetType.USER, targetSub, null)
    }

    /** Removes the post and records who and why in the same transaction; nothing is recorded when the removal fails. */
    @Transactional
    fun removePost(
        actorSub: UUID,
        postId: UUID,
        reason: String,
    ) {
        posts.removeByModerator(postId)
        record(actorSub, ActionType.REMOVE_POST, TargetType.POST, postId, reason)
    }

    @Transactional
    fun removeComment(
        actorSub: UUID,
        commentId: UUID,
        reason: String,
    ) {
        comments.removeByModerator(commentId)
        record(actorSub, ActionType.REMOVE_COMMENT, TargetType.COMMENT, commentId, reason)
    }

    private fun record(
        actorSub: UUID,
        action: ActionType,
        targetType: TargetType,
        targetId: UUID,
        reason: String?,
    ) {
        actions.save(ModerationAction(actorSub, action, targetType, targetId, reason, clock.instant()))
    }
}
