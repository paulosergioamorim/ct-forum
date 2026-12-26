package br.edu.ctforum.course.core

import br.edu.ctforum.course.persistence.Course
import br.edu.ctforum.course.persistence.CourseRepository
import br.edu.ctforum.shared.error.ApiException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class CourseService(
    private val courses: CourseRepository,
) {
    @Transactional(readOnly = true)
    fun list(): List<CourseDto> = courses.findAllOrdered().map { it.toDto() }

    /** 404 `course_not_found` when any of [ids] does not exist; an empty collection passes. One query whatever the size. */
    @Transactional(readOnly = true)
    fun requireAllExist(ids: Collection<UUID>) {
        val wanted = ids.toSet()
        if (wanted.isEmpty()) return
        if (courses.findExistingIds(wanted).toSet() != wanted) throw courseNotFound()
    }

    /** The unique index on `lower(name)` is what refuses a taken name, also between two admins at once. */
    @Transactional
    fun create(name: String): CourseDto =
        try {
            courses.saveAndFlush(Course(name)).toDto()
        } catch (_: DataIntegrityViolationException) {
            throw nameTaken()
        }

    @Transactional
    fun rename(
        id: UUID,
        name: String,
    ): CourseDto {
        val course = courses.findById(id).orElseThrow { courseNotFound() }
        course.name = name
        return try {
            courses.saveAndFlush(course).toDto()
        } catch (_: DataIntegrityViolationException) {
            throw nameTaken()
        }
    }

    private fun nameTaken() = ApiException(HttpStatus.CONFLICT, "course_name_taken", "A course with this name already exists.")

    private fun Course.toDto() = CourseDto(getId(), name)
}

fun courseNotFound() = ApiException(HttpStatus.NOT_FOUND, "course_not_found", "Course not found.")
