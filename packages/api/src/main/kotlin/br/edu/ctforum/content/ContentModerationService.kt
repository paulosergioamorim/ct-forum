package br.edu.ctforum.content

import java.util.UUID

/**
 * What the moderation module may do to content (AD-008 section 3): the one public entry of the `content` module for
 * removals. Votes, replies and `score` stay as they were.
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
