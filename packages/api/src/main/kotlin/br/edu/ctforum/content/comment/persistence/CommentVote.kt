package br.edu.ctforum.content.comment.persistence

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.IdClass
import jakarta.persistence.Table
import java.io.Serializable
import java.time.Instant
import java.util.UUID

data class CommentVoteId(
    val userSub: UUID = UUID(0, 0),
    val commentId: UUID = UUID(0, 0),
) : Serializable

/** Read-only mapping: votes are written by the native queries of [CommentVoteRepository], which keep `comment.score` in step. */
@Entity
@Table(name = "comment_vote")
@IdClass(CommentVoteId::class)
class CommentVote(
    @Id
    @Column(name = "user_sub", nullable = false, updatable = false)
    val userSub: UUID,
    @Id
    @Column(name = "comment_id", nullable = false, updatable = false)
    val commentId: UUID,
    @Column(name = "value", nullable = false, updatable = false)
    val value: Short,
    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant,
)
