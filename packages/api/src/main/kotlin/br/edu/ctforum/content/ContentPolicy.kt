package br.edu.ctforum.content

import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus
import java.util.UUID

/** Pure ABAC rules of the content module (AD-003): who may change a piece of content and in which state. No I/O. */
object ContentPolicy {
    const val MAX_DEPTH = 6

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

    /** Placeholders hide title, body and author whenever the status is not `ACTIVE` (plan Surface). */
    fun isVisible(status: ContentStatus): Boolean = status == ContentStatus.ACTIVE
}
