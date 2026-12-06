package br.edu.ctforum.content.comment.internal

import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface CommentRepository : JpaRepository<Comment, UUID> {
    /** Roots of a post after [after] in id order, which is creation order (UUID v7). */
    fun findByPostIdAndParentIdIsNullAndIdGreaterThanOrderById(
        postId: UUID,
        after: UUID,
        page: Pageable,
    ): List<Comment>

    /** Every descendant of the given roots, so the tree is assembled in memory without recursion. */
    fun findByRootIdInAndParentIdIsNotNullOrderById(rootIds: Collection<UUID>): List<Comment>

    /** Every comment of this author, in any state, oldest first. */
    fun findByAuthorSubOrderById(authorSub: UUID): List<Comment>

    /** Moderator removal as one conditional UPDATE (AD-012): 1 when it changed an `ACTIVE` row, 0 otherwise. */
    @Modifying
    @Query(
        value = "UPDATE comment SET status = 'REMOVED_BY_MODERATOR' WHERE id = :id AND status = 'ACTIVE'",
        nativeQuery = true,
    )
    fun markRemoved(
        @Param("id") id: UUID,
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
