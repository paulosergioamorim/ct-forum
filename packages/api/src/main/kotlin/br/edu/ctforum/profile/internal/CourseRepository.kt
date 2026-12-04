package br.edu.ctforum.profile.internal

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface CourseRepository : JpaRepository<Course, UUID> {
    @Query("SELECT c FROM Course c ORDER BY lower(c.name), c.id")
    fun findAllOrdered(): List<Course>

    @Query("SELECT count(c) > 0 FROM Course c WHERE lower(c.name) = lower(:name) AND (:excludeId IS NULL OR c.id <> :excludeId)")
    fun nameExists(
        @Param("name") name: String,
        @Param("excludeId") excludeId: UUID?,
    ): Boolean

    /** Which of [ids] exist, in one query. */
    @Query("SELECT c.id FROM Course c WHERE c.id IN :ids")
    fun findExistingIds(
        @Param("ids") ids: Collection<UUID>,
    ): List<UUID>
}
