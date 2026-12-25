package br.edu.ctforum.content.post.persistence

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.IdClass
import jakarta.persistence.Table
import java.io.Serializable
import java.time.Instant
import java.util.UUID

data class PostVoteId(
    val userSub: UUID = UUID(0, 0),
    val postId: UUID = UUID(0, 0),
) : Serializable

/** Read-only mapping: votes are written by the native queries of [PostVoteRepository], which keep `post.score` in step. */
@Entity
@Table(name = "post_vote")
@IdClass(PostVoteId::class)
class PostVote(
    @Id
    @Column(name = "user_sub", nullable = false, updatable = false)
    val userSub: UUID,
    @Id
    @Column(name = "post_id", nullable = false, updatable = false)
    val postId: UUID,
    @Column(name = "value", nullable = false, updatable = false)
    val value: Short,
    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant,
)
