package br.edu.ctforum.moderation

import br.edu.ctforum.content.ContentModerationService
import br.edu.ctforum.moderation.internal.ActionType
import br.edu.ctforum.moderation.internal.ModerationAction
import br.edu.ctforum.moderation.internal.ModerationActionRepository
import br.edu.ctforum.moderation.internal.TargetType
import br.edu.ctforum.profile.ProfileService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class ModerationService(
    private val profiles: ProfileService,
    private val content: ContentModerationService,
    private val actions: ModerationActionRepository,
) {
    /** Bans the user and records who and why; banning an already banned user changes and records nothing. */
    @Transactional
    fun ban(
        actorSub: UUID,
        targetSub: UUID,
        reason: String,
    ) {
        ModerationPolicy.checkCanBan(actorSub, targetSub)
        if (profiles.ban(targetSub)) actions.save(ModerationAction(actorSub, ActionType.BAN, TargetType.USER, targetSub, reason))
    }

    @Transactional
    fun unban(
        actorSub: UUID,
        targetSub: UUID,
    ) {
        if (profiles.unban(targetSub)) actions.save(ModerationAction(actorSub, ActionType.UNBAN, TargetType.USER, targetSub, null))
    }

    /** Removes the post and records who and why in the same transaction; nothing is recorded when the removal fails. */
    @Transactional
    fun removePost(
        actorSub: UUID,
        postId: UUID,
        reason: String,
    ) {
        content.removePost(postId)
        actions.save(ModerationAction(actorSub, ActionType.REMOVE_POST, TargetType.POST, postId, reason))
    }

    @Transactional
    fun removeComment(
        actorSub: UUID,
        commentId: UUID,
        reason: String,
    ) {
        content.removeComment(commentId)
        actions.save(ModerationAction(actorSub, ActionType.REMOVE_COMMENT, TargetType.COMMENT, commentId, reason))
    }
}
