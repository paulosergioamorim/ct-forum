package br.edu.ctforum.profile

import br.edu.ctforum.profile.internal.Course
import br.edu.ctforum.profile.internal.CourseRepository
import br.edu.ctforum.shared.ApiException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** What other modules may know about a course. */
data class CourseDto(
    val id: UUID,
    val name: String,
)

@Service
class CourseService(
    private val courses: CourseRepository,
) {
    @Transactional(readOnly = true)
    fun list(): List<CourseDto> = courses.findAllOrdered().map { it.toDto() }

    /** 404 `course_not_found` when any of [ids] does not exist; one query whatever the size. */
    @Transactional(readOnly = true)
    fun requireAllExist(ids: Collection<UUID>) {
        val wanted = ids.toSet()
        if (wanted.isEmpty()) return
        if (courses.findExistingIds(wanted).toSet() != wanted) throw courseNotFound()
    }

    /** The unique index on `lower(name)` decides a race between two admins. */
    @Transactional
    fun create(name: String): CourseDto {
        if (courses.nameExists(name, null)) throw nameTaken()
        return try {
            courses.saveAndFlush(Course(name)).toDto()
        } catch (_: DataIntegrityViolationException) {
            throw nameTaken()
        }
    }

    @Transactional
    fun rename(
        id: UUID,
        name: String,
    ): CourseDto {
        val course = courses.findById(id).orElseThrow { courseNotFound() }
        if (courses.nameExists(name, id)) throw nameTaken()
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
