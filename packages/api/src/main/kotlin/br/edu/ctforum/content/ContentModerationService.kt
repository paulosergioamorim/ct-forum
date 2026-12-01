package br.edu.ctforum.content

import br.edu.ctforum.content.internal.CommentRepository
import br.edu.ctforum.content.internal.PostRepository
import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * What the moderation module may do to content (AD-008 section 3). Removal is one conditional UPDATE, so two
 * moderators removing the same item at once change it once and the loser gets `content_removed` (AD-012).
 * Votes, replies and `score` stay as they were (criteria 37 and 46).
 */
@Service
class ContentModerationService(
    private val posts: PostRepository,
    private val comments: CommentRepository,
) {
    @Transactional
    fun removePost(id: UUID) {
        if (posts.markRemoved(id) == 1) return
        if (!posts.existsById(id)) throw ApiException(HttpStatus.NOT_FOUND, "post_not_found", "Post not found.")
        throw alreadyGone()
    }

    @Transactional
    fun removeComment(id: UUID) {
        if (comments.markRemoved(id) == 1) return
        if (!comments.existsById(id)) throw ApiException(HttpStatus.NOT_FOUND, "comment_not_found", "Comment not found.")
        throw alreadyGone()
    }

    private fun alreadyGone() = ApiException(HttpStatus.CONFLICT, "content_removed", "This content was deleted or removed.")
}
