package br.edu.ctforum.content

import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** Pure ABAC rules of the content module (AD-003): who may change a piece of content and in which state. No I/O. */
object ContentPolicy {
    const val MAX_DEPTH = 6

    /** How many people one body can notify (criterion 20). */
    const val MAX_MENTIONS = 10

    private val MENTION = Regex("(?<![A-Za-z0-9_])@([A-Za-z0-9_]+)")

    /** How long after `createdAt` the author may still edit (criteria 1-3); deleting is not bound by it. */
    val EDIT_WINDOW: Duration = Duration.ofMinutes(15)

    /**
     * Editing or deleting is for the author only, moderators and admins included (criteria 15 and 30); it is also
     * refused once the content is no longer `ACTIVE` (criteria 17 and 30). Authorship is checked first.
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
     * Editing: the author-and-state rules of [requireAuthorOfActive] first (criterion 5), then the window, counted
     * from [createdAt] only, so an earlier edit does not extend it (criteria 1-3): exactly [EDIT_WINDOW] is still
     * accepted, one second more is 422 `edit_window_closed`.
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
     * Course restriction on contributing (post, comment, vote; criteria 27-29): an empty [allowedCourseIds] is an open
     * category, staff skip the check, anyone else needs a course in the list; no course or another course is 403
     * `course_not_allowed`.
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

    /** Replying to content that is not `ACTIVE` is refused (criterion 27). */
    fun requireActive(status: ContentStatus) {
        if (status != ContentStatus.ACTIVE) {
            throw ApiException(HttpStatus.CONFLICT, "content_removed", "This content was deleted or removed.")
        }
    }

    /**
     * Depth of a new comment: 1 under a post, the parent's depth plus 1 under a comment. A parent already at
     * [MAX_DEPTH] is refused (criterion 26).
     */
    fun childDepth(parentDepth: Int?): Int {
        if (parentDepth == null) return 1
        if (parentDepth >= MAX_DEPTH) {
            throw ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "max_depth_exceeded", "Replies stop at level $MAX_DEPTH.")
        }
        return parentDepth + 1
    }

    /** A comment says something: one left empty by the removal of an address is refused (plan markdown criterion 18). */
    fun requireCommentBody(body: String) {
        if (body.isEmpty()) throw ApiException(HttpStatus.BAD_REQUEST, "validation_failed", "The comment is empty.")
    }

    /**
     * The nicknames a body mentions, lowercased, each once, in the order they first appear (criteria 17 and 20): in the
     * text the body displays as Markdown ([Markdown.mentionableText], so code mentions nobody), an `@` at the start or
     * after a character outside `[A-Za-z0-9_]`, followed by the longest run of those characters.
     */
    fun mentionedNicknames(body: String): List<String> =
        MENTION
            .findAll(Markdown.mentionableText(body))
            .map { it.groupValues[1].lowercase() }
            .distinct()
            .toList()

    /**
     * What an edit added (criterion 24): the nicknames of [after] that [before] did not have, in the order of [after].
     * It compares what is written, not who holds it, so a mention that stays is never read again: its nickname may
     * have found an owner, or another one, since (criterion 23).
     */
    fun addedNicknames(
        before: List<String>,
        after: List<String>,
    ): List<String> {
        val kept = before.toSet()
        return after.filterNot { it in kept }
    }

    /**
     * Who a body mentions (criteria 19 and 20): [nicknames] in order of appearance, the ones that belong to nobody and
     * the author left out, then the first [MAX_MENTIONS]. [repliedToSub], whom a comment answers, is told by the reply:
     * when mentioned it stays in the result without taking one of those places.
     */
    fun mentionedUsers(
        nicknames: List<String>,
        ownerOf: Map<String, UUID>,
        authorSub: UUID,
        repliedToSub: UUID?,
    ): Set<UUID> {
        val found = nicknames.mapNotNull { ownerOf[it] }.filter { it != authorSub }.distinct()
        val counted = found.filter { it != repliedToSub }.take(MAX_MENTIONS).toSet()
        return found.filter { it == repliedToSub || it in counted }.toCollection(LinkedHashSet())
    }

    /** Placeholders hide title, body and author whenever the status is not `ACTIVE` (plan Surface). */
    fun isVisible(status: ContentStatus): Boolean = status == ContentStatus.ACTIVE
}
