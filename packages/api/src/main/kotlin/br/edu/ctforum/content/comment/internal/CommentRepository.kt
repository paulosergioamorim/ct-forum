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
}
