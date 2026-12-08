package br.edu.ctforum.content

import java.util.UUID

/**
 * What other modules may ask of posts and comments: moderator removals, which leave votes, replies and `score` as
 * they were.
 */
interface ContentModerationService {
    /** Moderator removal: 404 `post_not_found` when absent, 409 `content_removed` when it was not `ACTIVE`. */
    fun removePost(id: UUID)

    /** Moderator removal: 404 `comment_not_found` when absent, 409 `content_removed` when it was not `ACTIVE`. */
    fun removeComment(id: UUID)
}
