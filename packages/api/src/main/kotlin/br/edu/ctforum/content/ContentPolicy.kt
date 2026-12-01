package br.edu.ctforum.content

import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus
import java.util.UUID

/** Pure ABAC rules of the content module (AD-003): who may change a piece of content and in which state. No I/O. */
object ContentPolicy {
    /**
     * Editing or deleting is for the author only, moderators and admins included (criterion 15); it is also
     * refused once the content is no longer `ACTIVE` (criterion 17). Authorship is checked first.
     */
    fun requireAuthorOfActive(
        authorSub: UUID,
        actorSub: UUID,
        status: ContentStatus,
    ) {
        if (authorSub != actorSub) throw ApiException(HttpStatus.FORBIDDEN, "not_author", "Only the author can change this content.")
        if (status !=
            ContentStatus.ACTIVE
        ) {
            throw ApiException(HttpStatus.CONFLICT, "content_removed", "This content was deleted or removed.")
        }
    }

    /** Placeholders hide title, body and author whenever the status is not `ACTIVE` (plan Surface). */
    fun isVisible(status: ContentStatus): Boolean = status == ContentStatus.ACTIVE
}
