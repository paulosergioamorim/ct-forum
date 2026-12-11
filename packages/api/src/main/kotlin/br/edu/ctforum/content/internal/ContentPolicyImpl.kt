package br.edu.ctforum.content.internal

import br.edu.ctforum.content.ContentPolicy
import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** Pure ABAC rules of the content module (AD-003): no I/O. */
@Component
class ContentPolicyImpl : ContentPolicy {
    /** Authorship is checked before state (criteria 15, 17 and 30). */
    override fun requireAuthorOfActive(
        authorSub: UUID,
        actorSub: UUID,
        status: ContentStatus,
    ) {
        if (authorSub != actorSub) throw ApiException(HttpStatus.FORBIDDEN, "not_author", "Only the author can change this content.")
        requireActive(status)
    }

    /** The window does not restart on an earlier edit (criteria 1-3 and 5); deleting is not bound by it. */
    override fun requireEditable(
        authorSub: UUID,
        actorSub: UUID,
        status: ContentStatus,
        createdAt: Instant,
        now: Instant,
    ) {
        requireAuthorOfActive(authorSub, actorSub, status)
        if (Duration.between(createdAt, now) > EDIT_WINDOW) {
            throw ApiException(
                HttpStatus.UNPROCESSABLE_CONTENT,
                "edit_window_closed",
                "Content can only be edited in the first ${EDIT_WINDOW.toMinutes()} minutes.",
            )
        }
    }

    override fun requireCourseAllowed(
        allowedCourseIds: Set<UUID>,
        actorCourseId: UUID?,
        isStaff: Boolean,
    ) {
        if (allowedCourseIds.isEmpty() || isStaff) return
        if (actorCourseId == null || actorCourseId !in allowedCourseIds) {
            throw ApiException(HttpStatus.FORBIDDEN, "course_not_allowed", "This category is open only to some courses.")
        }
    }

    override fun requireActive(status: ContentStatus) {
        if (status != ContentStatus.ACTIVE) {
            throw ApiException.contentRemoved()
        }
    }

    override fun childDepth(parentDepth: Int?): Int {
        if (parentDepth == null) return 1
        if (parentDepth >= MAX_DEPTH) {
            throw ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "max_depth_exceeded", "Replies stop at level $MAX_DEPTH.")
        }
        return parentDepth + 1
    }

    override fun evidenceEndsAt(removedAt: Instant): Instant = removedAt.plus(EVIDENCE_PERIOD)

    override fun evidenceCutoff(now: Instant): Instant = now.minus(EVIDENCE_PERIOD)

    override fun requireCommentBody(body: String) {
        if (body.isEmpty()) throw ApiException.validation("The comment is empty.")
    }

    override fun isVisible(status: ContentStatus): Boolean = status == ContentStatus.ACTIVE

    companion object {
        const val MAX_DEPTH = 6

        /** How long after `createdAt` the author may still edit (criteria 1-3). */
        val EDIT_WINDOW: Duration = Duration.ofMinutes(15)

        /** How long what a moderator removed is kept as evidence. */
        val EVIDENCE_PERIOD: Duration = Duration.ofDays(90)
    }
}
