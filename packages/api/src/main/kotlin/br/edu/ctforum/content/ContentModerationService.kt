package br.edu.ctforum.content

import br.edu.ctforum.content.comment.CommentService
import br.edu.ctforum.content.post.PostService
import org.springframework.stereotype.Service
import java.util.UUID

/**
 * What the moderation module may do to content (AD-008 section 3): the one public entry of the `content` module for
 * removals. Each slice owns its removal (one conditional UPDATE, AD-012); votes, replies and `score` stay as they were
 * (criteria 37 and 46).
 */
@Service
class ContentModerationService(
    private val posts: PostService,
    private val comments: CommentService,
) {
    fun removePost(id: UUID) = posts.removeByModerator(id)

    fun removeComment(id: UUID) = comments.removeByModerator(id)

    /** Author, state and preview of many posts with one query; ids that do not exist are absent from the map. */
    fun postTargets(ids: Collection<UUID>): Map<UUID, ContentTargetDto> = posts.targets(ids)

    /** Author, state and preview of many comments with one query; ids that do not exist are absent from the map. */
    fun commentTargets(ids: Collection<UUID>): Map<UUID, ContentTargetDto> = comments.targets(ids)
}
