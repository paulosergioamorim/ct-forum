package br.edu.ctforum.content.category.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface CategoryRepository : JpaRepository<Category, UUID> {
    @Query("SELECT c FROM Category c ORDER BY lower(c.name), c.id")
    fun findAllOrdered(): List<Category>

    @Query("SELECT count(c) > 0 FROM Category c WHERE lower(c.name) = lower(:name) AND (:excludeId IS NULL OR c.id <> :excludeId)")
    fun nameExists(
        @Param("name") name: String,
        @Param("excludeId") excludeId: UUID?,
    ): Boolean

    @Query("SELECT count(c) > 0 FROM Category c WHERE lower(c.slug) = lower(:slug)")
    fun slugExists(
        @Param("slug") slug: String,
    ): Boolean
}
