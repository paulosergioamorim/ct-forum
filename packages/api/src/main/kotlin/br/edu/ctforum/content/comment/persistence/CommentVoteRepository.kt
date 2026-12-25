package br.edu.ctforum.content.comment.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

/** Every method that changes a vote or a score is one SQL statement; none reads a value to write it back. */
interface CommentVoteRepository : JpaRepository<CommentVote, CommentVoteId> {
    /** Returns 1 when the user had no vote, 0 when one exists (waits for a concurrent insert to commit first). */
    @Modifying
    @Query(
        value = """
            INSERT INTO comment_vote (user_sub, comment_id, value, created_at)
            VALUES (:user, :comment, :value, now())
            ON CONFLICT DO NOTHING
        """,
        nativeQuery = true,
    )
    fun insertIfAbsent(
        @Param("user") user: UUID,
        @Param("comment") comment: UUID,
        @Param("value") value: Int,
    ): Int

    /** Flips an existing vote; returns 0 when it already has [value]. Concurrent flips of one row serialize on its lock. */
    @Modifying
    @Query(
        value = "UPDATE comment_vote SET value = :value WHERE user_sub = :user AND comment_id = :comment AND value <> :value",
        nativeQuery = true,
    )
    fun changeValue(
        @Param("user") user: UUID,
        @Param("comment") comment: UUID,
        @Param("value") value: Int,
    ): Int

    /** Deletes the vote and returns its value, or nothing when there was none. */
    @Query(
        value = "DELETE FROM comment_vote WHERE user_sub = :user AND comment_id = :comment RETURNING value::int",
        nativeQuery = true,
    )
    fun deleteReturningValue(
        @Param("user") user: UUID,
        @Param("comment") comment: UUID,
    ): Int?

    @Modifying
    @Query(value = "UPDATE comment SET score = score + :delta WHERE id = :comment", nativeQuery = true)
    fun addToScore(
        @Param("comment") comment: UUID,
        @Param("delta") delta: Int,
    ): Int

    @Query(value = "SELECT score FROM comment WHERE id = :comment", nativeQuery = true)
    fun scoreOf(
        @Param("comment") comment: UUID,
    ): Int

    fun findByUserSubOrderByCreatedAtAscCommentIdAsc(userSub: UUID): List<CommentVote>

    @Query("SELECT v FROM CommentVote v WHERE v.userSub = :user AND v.commentId IN :comments")
    fun findByUserAndComments(
        @Param("user") user: UUID,
        @Param("comments") comments: Collection<UUID>,
    ): List<CommentVote>

    /** Removes every vote of a user without touching a score (plan lgpd criterion 18). */
    @Modifying
    @Query(value = "DELETE FROM comment_vote WHERE user_sub = :user", nativeQuery = true)
    fun deleteAllOf(
        @Param("user") user: UUID,
    ): Int
}
