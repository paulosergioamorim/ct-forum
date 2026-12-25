package br.edu.ctforum.content.core

import br.edu.ctforum.shared.error.ApiException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** The rules of who may change a piece of content and in which state (AD-003). No I/O. */
@Component
class ContentPolicy {
    /**
     * Editing or deleting is for the author only, moderators and admins included: anyone else is 403 `not_author`. Then
     * the content must be `ACTIVE`, as in [requireActive]. Authorship is checked before state (criteria 15, 17 and 30).
     */
    fun requireAuthorOfActive(
        authorSub: UUID,
        actorSub: UUID,
        status: ContentStatus,
    ) {
        if (authorSub != actorSub) throw ApiException(HttpStatus.FORBIDDEN, "not_author", "Only the author can change this content.")
        requireActive(status)
    }

    /**
     * Editing: the rules of [requireAuthorOfActive] first, then the window of 15 minutes counted from [createdAt] only:
     * exactly 15 minutes is still accepted, later is 422 `edit_window_closed`. The window does not restart on an
     * earlier edit (criteria 1-3 and 5); deleting is not bound by it.
     */
    fun requireEditable(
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

    /**
     * Course restriction on contributing (post, comment, vote): an empty [allowedCourseIds] is an open category, staff
     * skip the check, anyone else needs a course in the list; no course or another course is 403 `course_not_allowed`.
     */
    fun requireCourseAllowed(
        allowedCourseIds: Set<UUID>,
        actorCourseId: UUID?,
        isStaff: Boolean,
    ) {
        if (allowedCourseIds.isEmpty() || isStaff) return
        if (actorCourseId == null || actorCourseId !in allowedCourseIds) {
            throw ApiException(HttpStatus.FORBIDDEN, "course_not_allowed", "This category is open only to some courses.")
        }
    }

    /** Content that is not `ACTIVE` is refused with 409 `content_removed`. */
    fun requireActive(status: ContentStatus) {
        if (status != ContentStatus.ACTIVE) {
            throw ApiException.contentRemoved()
        }
    }

    /**
     * Depth of a new comment: 1 under a post ([parentDepth] null), the parent's depth plus 1 under a comment. A parent
     * already at level 6 is 422 `max_depth_exceeded`.
     */
    fun childDepth(parentDepth: Int?): Int {
        if (parentDepth == null) return 1
        if (parentDepth >= MAX_DEPTH) {
            throw ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "max_depth_exceeded", "Replies stop at level $MAX_DEPTH.")
        }
        return parentDepth + 1
    }

    /** Until when what a moderator removed at [removedAt] is kept as evidence: 90 days (AD-053, AD-054). */
    fun evidenceEndsAt(removedAt: Instant): Instant = removedAt.plus(EVIDENCE_PERIOD)

    /** The latest removal time whose evidence period is over at [now]. */
    fun evidenceCutoff(now: Instant): Instant = now.minus(EVIDENCE_PERIOD)

    /** An empty comment body, as one left empty by the removal of an address, is 400 `validation_failed`. */
    fun requireCommentBody(body: String) {
        if (body.isEmpty()) throw ApiException.validation("The comment is empty.")
    }

    /** Whether title, body and author may be shown: only when the status is `ACTIVE`. */
    fun isVisible(status: ContentStatus): Boolean = status == ContentStatus.ACTIVE

    companion object {
        const val MAX_DEPTH = 6

        /** How long after `createdAt` the author may still edit (criteria 1-3). */
        val EDIT_WINDOW: Duration = Duration.ofMinutes(15)

        val EVIDENCE_PERIOD: Duration = Duration.ofDays(90)
    }
}
