package br.edu.ctforum.content.post.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

/** Every method that changes a vote or a score is one SQL statement; none reads a value to write it back. */
interface PostVoteRepository : JpaRepository<PostVote, PostVoteId> {
    /** Returns 1 when the user had no vote, 0 when one exists (waits for a concurrent insert to commit first). */
    @Modifying
    @Query(
        value = "INSERT INTO post_vote (user_sub, post_id, value, created_at) VALUES (:user, :post, :value, now()) ON CONFLICT DO NOTHING",
        nativeQuery = true,
    )
    fun insertIfAbsent(
        @Param("user") user: UUID,
        @Param("post") post: UUID,
        @Param("value") value: Int,
    ): Int

    /** Flips an existing vote; returns 0 when it already has [value]. Concurrent flips of one row serialize on its lock. */
    @Modifying
    @Query(
        value = "UPDATE post_vote SET value = :value WHERE user_sub = :user AND post_id = :post AND value <> :value",
        nativeQuery = true,
    )
    fun changeValue(
        @Param("user") user: UUID,
        @Param("post") post: UUID,
        @Param("value") value: Int,
    ): Int

    /** Deletes the vote and returns its value, or nothing when there was none. */
    @Query(
        value = "DELETE FROM post_vote WHERE user_sub = :user AND post_id = :post RETURNING value::int",
        nativeQuery = true,
    )
    fun deleteReturningValue(
        @Param("user") user: UUID,
        @Param("post") post: UUID,
    ): Int?

    @Modifying
    @Query(value = "UPDATE post SET score = score + :delta WHERE id = :post", nativeQuery = true)
    fun addToScore(
        @Param("post") post: UUID,
        @Param("delta") delta: Int,
    ): Int

    @Query(value = "SELECT score FROM post WHERE id = :post", nativeQuery = true)
    fun scoreOf(
        @Param("post") post: UUID,
    ): Int

    fun findByUserSubOrderByCreatedAtAscPostIdAsc(userSub: UUID): List<PostVote>

    @Query("SELECT v FROM PostVote v WHERE v.userSub = :user AND v.postId IN :posts")
    fun findByUserAndPosts(
        @Param("user") user: UUID,
        @Param("posts") posts: Collection<UUID>,
    ): List<PostVote>

    /** Removes every vote of a user without touching a score (plan lgpd criterion 18). */
    @Modifying
    @Query(value = "DELETE FROM post_vote WHERE user_sub = :user", nativeQuery = true)
    fun deleteAllOf(
        @Param("user") user: UUID,
    ): Int
}
