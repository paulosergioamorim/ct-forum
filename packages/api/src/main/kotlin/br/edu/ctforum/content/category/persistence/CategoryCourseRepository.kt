package br.edu.ctforum.content.category.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface CategoryCourseRepository : JpaRepository<CategoryCourse, CategoryCourseId> {
    /** The allowed courses of many categories in one query (AD-021); categories without a row are absent. */
    fun findByCategoryIdIn(categoryIds: Collection<UUID>): List<CategoryCourse>

    /** Runs at once (not at flush), so the inserts that follow in the same transaction see an empty list. */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM CategoryCourse cc WHERE cc.categoryId = :categoryId")
    fun deleteAllByCategory(
        @Param("categoryId") categoryId: UUID,
    ): Int
}
