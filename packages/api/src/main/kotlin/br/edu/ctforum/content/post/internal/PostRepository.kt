package br.edu.ctforum.content.post.internal

import br.edu.ctforum.content.ContentStatus
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface PostRepository : JpaRepository<Post, UUID> {
    /** Feed `new`, first page: ids are UUID v7, so `id DESC` is newest first (plan door 2). Backed by `post_category_new_idx`. */
    fun findByCategoryIdAndStatusOrderByIdDesc(
        categoryId: UUID,
        status: ContentStatus,
        page: Pageable,
    ): List<Post>

    fun findByCategoryIdAndStatusAndIdLessThanOrderByIdDesc(
        categoryId: UUID,
        status: ContentStatus,
        before: UUID,
        page: Pageable,
    ): List<Post>

    /** Feed `top`, first page: score then id, only posts created at or after [since] (criterion 21). Backed by `post_category_top_idx`. */
    @Query(
        "select p from Post p where p.categoryId = :category and p.status = :status and p.createdAt >= :since " +
            "order by p.score desc, p.id desc",
    )
    fun findTop(
        @Param("category") categoryId: UUID,
        @Param("status") status: ContentStatus,
        @Param("since") since: Instant,
        page: Pageable,
    ): List<Post>

    /** Feed `top` after the keyset `(score, id)` of the last item sent. */
    @Query(
        "select p from Post p where p.categoryId = :category and p.status = :status and p.createdAt >= :since " +
            "and (p.score < :score or (p.score = :score and p.id < :id)) order by p.score desc, p.id desc",
    )
    fun findTopAfter(
        @Param("category") categoryId: UUID,
        @Param("status") status: ContentStatus,
        @Param("since") since: Instant,
        @Param("score") score: Int,
        @Param("id") id: UUID,
        page: Pageable,
    ): List<Post>

    /** Moderator removal as one conditional UPDATE (AD-012): 1 when it changed an `ACTIVE` row, 0 otherwise. */
    @Modifying
    @Query(
        value = "UPDATE post SET status = 'REMOVED_BY_MODERATOR' WHERE id = :id AND status = 'ACTIVE'",
        nativeQuery = true,
    )
    fun markRemoved(
        @Param("id") id: UUID,
    ): Int
}
