package br.edu.ctforum.content

import java.time.Instant
import java.util.UUID

/** The rules of who may change a piece of content and in which state (AD-003). No I/O. */
interface ContentPolicy {
    /**
     * Editing or deleting is for the author only, moderators and admins included: anyone else is 403 `not_author`. Then
     * the content must be `ACTIVE`, as in [requireActive].
     */
    fun requireAuthorOfActive(
        authorSub: UUID,
        actorSub: UUID,
        status: ContentStatus,
    )

    /**
     * Editing: the rules of [requireAuthorOfActive] first, then the window of 15 minutes counted from [createdAt] only:
     * exactly 15 minutes is still accepted, later is 422 `edit_window_closed`.
     */
    fun requireEditable(
        authorSub: UUID,
        actorSub: UUID,
        status: ContentStatus,
        createdAt: Instant,
        now: Instant,
    )

    /**
     * Course restriction on contributing (post, comment, vote): an empty [allowedCourseIds] is an open category, staff
     * skip the check, anyone else needs a course in the list; no course or another course is 403 `course_not_allowed`.
     */
    fun requireCourseAllowed(
        allowedCourseIds: Set<UUID>,
        actorCourseId: UUID?,
        isStaff: Boolean,
    )

    /** Content that is not `ACTIVE` is refused with 409 `content_removed`. */
    fun requireActive(status: ContentStatus)

    /**
     * Depth of a new comment: 1 under a post ([parentDepth] null), the parent's depth plus 1 under a comment. A parent
     * already at level 6 is 422 `max_depth_exceeded`.
     */
    fun childDepth(parentDepth: Int?): Int

    /** An empty comment body, as one left empty by the removal of an address, is 400 `validation_failed`. */
    fun requireCommentBody(body: String)

    /** Whether title, body and author may be shown: only when the status is `ACTIVE`. */
    fun isVisible(status: ContentStatus): Boolean

    /** Until when what a moderator removed at [removedAt] is kept as evidence: 90 days (AD-053, AD-054). */
    fun evidenceEndsAt(removedAt: Instant): Instant

    /** The latest removal time whose evidence period is over at [now]. */
    fun evidenceCutoff(now: Instant): Instant
}
