package br.edu.ctforum.content.comment.internal

import jakarta.persistence.LockModeType
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Slice
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface CommentRepository : JpaRepository<Comment, UUID> {
    /** Roots of a post after [after] in id order, which is creation order (UUID v7). */
    fun findByPostIdAndParentIdIsNullAndIdGreaterThanOrderById(
        postId: UUID,
        after: UUID,
        page: Pageable,
    ): Slice<Comment>

    /** Every descendant of the given roots, so the tree is assembled in memory without recursion. */
    fun findByRootIdInAndParentIdIsNotNullOrderById(rootIds: Collection<UUID>): List<Comment>

    /** Every comment of this author, in any state, oldest first. */
    fun findByAuthorSubOrderById(authorSub: UUID): List<Comment>

    /**
     * The comment with its row locked until commit: for a change that writes the entity, so it cannot undo a removal or
     * an erasure made meanwhile.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Comment c WHERE c.id = :id")
    fun findForUpdate(
        @Param("id") id: UUID,
    ): Comment?

    /** Moderator removal as one conditional UPDATE (AD-012): 1 when it changed an `ACTIVE` row, 0 otherwise. */
    @Modifying
    @Query(
        value = "UPDATE comment SET status = 'REMOVED_BY_MODERATOR', removed_at = :now WHERE id = :id AND status = 'ACTIVE'",
        nativeQuery = true,
    )
    fun markRemoved(
        @Param("id") id: UUID,
        @Param("now") now: Instant,
    ): Int

    /**
     * The comments of deleted accounts, or only those of [authorSub], that a moderator removed at [removedUpTo] or before
     * and that still hold their text. Whether an account is deleted is known by `profile`, hence the read only join with
     * its table (AD-021 section 3).
     */
    @Query(
        value = """
            SELECT c.id
            FROM comment c
            JOIN user_profile u ON u.sub = c.author_sub
            WHERE u.deleted AND c.status = 'REMOVED_BY_MODERATOR' AND c.removed_at <= :removedUpTo AND c.body <> ''
                AND (CAST(:author AS uuid) IS NULL OR c.author_sub = CAST(:author AS uuid))
        """,
        nativeQuery = true,
    )
    fun findExpiredRemovalsOfDeletedAccounts(
        @Param("removedUpTo") removedUpTo: Instant,
        @Param("author") authorSub: UUID?,
    ): List<UUID>

    @Modifying(clearAutomatically = true)
    @Query(value = "UPDATE comment SET body = '' WHERE id IN (:ids)", nativeQuery = true)
    fun eraseText(
        @Param("ids") ids: Collection<UUID>,
    ): Int

    /** The `ACTIVE` comments of these authors become deleted by them. */
    @Modifying
    @Query(
        value = "UPDATE comment SET status = 'DELETED_BY_AUTHOR' WHERE author_sub IN (:authors) AND status = 'ACTIVE'",
        nativeQuery = true,
    )
    fun markDeletedOfAuthors(
        @Param("authors") authors: Collection<UUID>,
    ): Int

    /** Erases the words of the comments these authors deleted. */
    @Modifying
    @Query(value = "UPDATE comment SET body = '' WHERE author_sub IN (:authors) AND status = 'DELETED_BY_AUTHOR'", nativeQuery = true)
    fun eraseDeletedTextOfAuthors(
        @Param("authors") authors: Collection<UUID>,
    ): Int

    @Modifying(clearAutomatically = true)
    @Query(value = "UPDATE comment SET author_sub = :pseudonym WHERE author_sub = :sub", nativeQuery = true)
    fun reassign(
        @Param("sub") sub: UUID,
        @Param("pseudonym") pseudonym: UUID,
    ): Int
}
