package br.edu.ctforum.profile.internal

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface CourseRepository : JpaRepository<Course, UUID> {
    @Query("select c from Course c order by lower(c.name), c.id")
    fun findAllOrdered(): List<Course>

    @Query("select count(c) > 0 from Course c where lower(c.name) = lower(:name) and (:excludeId is null or c.id <> :excludeId)")
    fun nameExists(
        @Param("name") name: String,
        @Param("excludeId") excludeId: UUID?,
    ): Boolean

    /** Which of [ids] exist, in one query. */
    @Query("select c.id from Course c where c.id in :ids")
    fun findExistingIds(
        @Param("ids") ids: Collection<UUID>,
    ): List<UUID>
}
