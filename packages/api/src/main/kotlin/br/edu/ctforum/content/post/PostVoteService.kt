package br.edu.ctforum.content.post

import br.edu.ctforum.content.ContentPolicy
import br.edu.ctforum.content.VoteResponse
import br.edu.ctforum.content.category.CategoryService
import br.edu.ctforum.content.post.internal.PostRepository
import br.edu.ctforum.content.post.internal.PostVoteRepository
import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * Votes on posts (criteria 31-37). The vote row and `post.score` change in one transaction, and `score` only ever
 * moves by `score = score + :delta` in SQL (plan phase-1 door 4): reading it to write it back would lose updates.
 * Voting needs no author check (criterion 34); deleted or removed posts reject votes but keep the old ones (criterion 37).
 */
@Service
class PostVoteService(
    private val posts: PostRepository,
    private val votes: PostVoteRepository,
    private val categories: CategoryService,
) {
    @Transactional
    fun vote(
        postId: UUID,
        userSub: UUID,
        value: Int,
        isStaff: Boolean,
    ): VoteResponse {
        if (value != 1 && value != -1) throw ApiException(HttpStatus.BAD_REQUEST, "validation_failed", "value must be 1 or -1.")
        val categoryId = requireActive(postId)
        categories.requireCanContribute(categoryId, userSub, isStaff)
        // New vote adds `value`; flipping an existing one moves the score by twice that; the same value changes nothing.
        // Each step is one statement, so a concurrent request for the same user and post waits on the row instead of racing.
        val delta =
            when {
                votes.insertIfAbsent(userSub, postId, value) == 1 -> value
                votes.changeValue(userSub, postId, value) == 1 -> 2 * value
                else -> 0
            }
        return respond(postId, delta, value)
    }

    @Transactional
    fun unvote(
        postId: UUID,
        userSub: UUID,
    ): VoteResponse {
        requireActive(postId)
        val delta = -(votes.deleteReturningValue(userSub, postId) ?: 0)
        return respond(postId, delta, 0)
    }

    private fun respond(
        postId: UUID,
        delta: Int,
        myVote: Int,
    ): VoteResponse {
        if (delta != 0) votes.addToScore(postId, delta)
        return VoteResponse(votes.scoreOf(postId), myVote)
    }

    /** Returns the category of the post. */
    private fun requireActive(postId: UUID): UUID {
        val post =
            posts.findById(postId).orElseThrow {
                ApiException(HttpStatus.NOT_FOUND, "post_not_found", "Post not found.")
            }
        if (!ContentPolicy.isVisible(post.status)) {
            throw ApiException(HttpStatus.CONFLICT, "content_removed", "This content was deleted or removed.")
        }
        return post.categoryId
    }
}
