package br.edu.ctforum.content.comment.core

import br.edu.ctforum.content.category.core.CategoryService
import br.edu.ctforum.content.comment.persistence.CommentRepository
import br.edu.ctforum.content.comment.persistence.CommentVoteRepository
import br.edu.ctforum.content.core.ContentPolicy
import br.edu.ctforum.content.core.VoteResponse
import br.edu.ctforum.content.post.core.PostService
import br.edu.ctforum.shared.error.ApiException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * Votes on comments (criterion 38, the rules of criteria 31-37). The vote row and `comment.score` change in one transaction, and `score` only ever
 * moves by `score = score + :delta` in SQL (plan phase-1 door 4): reading it to write it back would lose updates.
 * Voting needs no author check (criterion 34); deleted or removed comments reject votes but keep the old ones (criterion 37).
 */
@Service
class CommentVoteService(
    private val comments: CommentRepository,
    private val votes: CommentVoteRepository,
    private val postsOfComments: PostService,
    private val categories: CategoryService,
    private val policy: ContentPolicy,
) {
    @Transactional
    fun vote(
        commentId: UUID,
        userSub: UUID,
        value: Int,
        isStaff: Boolean,
    ): VoteResponse {
        if (value != 1 && value != -1) throw ApiException.validation("value must be 1 or -1.")
        val postId = requireActive(commentId)
        categories.requireCanContribute(postsOfComments.categoryIdOf(postId), userSub, isStaff)
        // New vote adds `value`; flipping an existing one moves the score by twice that; the same value changes nothing.
        // Each step is one statement, so a concurrent request for the same user and comment waits on the row instead of racing.
        val delta =
            when {
                votes.insertIfAbsent(userSub, commentId, value) == 1 -> value
                votes.changeValue(userSub, commentId, value) == 1 -> 2 * value
                else -> 0
            }
        return respond(commentId, delta, value)
    }

    @Transactional
    fun unvote(
        commentId: UUID,
        userSub: UUID,
    ): VoteResponse {
        requireActive(commentId)
        val delta = -(votes.deleteReturningValue(userSub, commentId) ?: 0)
        return respond(commentId, delta, 0)
    }

    private fun respond(
        commentId: UUID,
        delta: Int,
        myVote: Int,
    ): VoteResponse {
        if (delta != 0) votes.addToScore(commentId, delta)
        return VoteResponse(votes.scoreOf(commentId), myVote)
    }

    /** Returns the post of the comment. */
    private fun requireActive(commentId: UUID): UUID {
        val comment =
            comments.findById(commentId).orElseThrow { ApiException.commentNotFound() }
        policy.requireActive(comment.status)
        return comment.postId
    }
}
