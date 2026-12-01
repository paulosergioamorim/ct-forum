package br.edu.ctforum.content.category.internal

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface CategoryRepository : JpaRepository<Category, UUID> {
    @Query("select c from Category c order by lower(c.name), c.id")
    fun findAllOrdered(): List<Category>

    @Query("select count(c) > 0 from Category c where lower(c.name) = lower(:name) and (:excludeId is null or c.id <> :excludeId)")
    fun nameExists(
        @Param("name") name: String,
        @Param("excludeId") excludeId: UUID?,
    ): Boolean

    @Query("select count(c) > 0 from Category c where lower(c.slug) = lower(:slug)")
    fun slugExists(
        @Param("slug") slug: String,
    ): Boolean
}
