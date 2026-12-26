package layoutfixture.course.http

import layoutfixture.course.core.CourseService
import layoutfixture.course.persistence.CourseEntity

class CourseController(
    val courses: CourseService,
)

/** Breaks the rule of `persistence`: `http` uses it. */
class HttpUsingPersistence(
    val course: CourseEntity,
)
