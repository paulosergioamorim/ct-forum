package br.edu.ctforum.content.internal

import br.edu.ctforum.content.ContentStatus
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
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
}
