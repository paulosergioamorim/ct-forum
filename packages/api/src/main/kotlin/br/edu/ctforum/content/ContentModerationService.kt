package br.edu.ctforum.content

import java.util.UUID

/**
 * What other modules may ask about posts and comments: moderator removals, which leave votes, replies and `score` as
 * they were, and who wrote a content, its state and its preview.
 */
interface ContentModerationService {
    /** Moderator removal: 404 `post_not_found` when absent, 409 `content_removed` when it was not `ACTIVE`. */
    fun removePost(id: UUID)

    /** Moderator removal: 404 `comment_not_found` when absent, 409 `content_removed` when it was not `ACTIVE`. */
    fun removeComment(id: UUID)

    /** Author, state and preview of many posts with one query; ids that do not exist are absent from the map. */
    fun postTargets(ids: Collection<UUID>): Map<UUID, ContentTargetDto>

    /** Author, state and preview of many comments with one query; ids that do not exist are absent from the map. */
    fun commentTargets(ids: Collection<UUID>): Map<UUID, ContentTargetDto>
}
