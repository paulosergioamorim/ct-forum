package layoutfixture.course.core

import layoutfixture.course.http.CourseController
import org.springframework.stereotype.Service

enum class CourseStatus { OPEN, CLOSED }

data class CourseName(
    val value: String,
)

@Service
class CourseService

/** Implemented by a bean, so it is one. */
interface CourseCatalog

@Service
class RemoteCourseCatalog : CourseCatalog

/** Breaks the rule of `http`: `core` uses it. */
class CoreUsingHttp(
    val controller: CourseController,
)
