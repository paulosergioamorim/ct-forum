package br.edu.ctforum.content.internal

import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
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
}
