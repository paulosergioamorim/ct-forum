package br.edu.ctforum.moderation.internal

import br.edu.ctforum.shared.error.ApiException
import org.springframework.http.HttpStatus
import java.util.UUID

/** Pure moderation rules (AD-003): no I/O, so unit tests reach every branch. */
object ModerationPolicy {
    /** A moderator or admin cannot ban themselves (plan phase-1 criterion 40). */
    fun checkCanBan(
        actorSub: UUID,
        targetSub: UUID,
    ) {
        if (actorSub == targetSub) throw ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "cannot_ban_self", "You cannot ban yourself.")
    }
}
