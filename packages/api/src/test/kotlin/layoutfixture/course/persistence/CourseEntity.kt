package layoutfixture.course.persistence

import layoutfixture.course.core.CourseCatalog
import layoutfixture.course.core.CourseName
import layoutfixture.course.core.CourseService
import layoutfixture.course.core.CourseStatus
import layoutfixture.course.http.CourseController

/** Enums and data classes of `core` are allowed. */
class CourseEntity(
    val name: CourseName,
    val status: CourseStatus,
)

/** Breaks the rule of `http`: `persistence` uses it. */
class PersistenceUsingHttp(
    val controller: CourseController,
)

/** Breaks the rule of the beans of `core`. */
class PersistenceUsingService(
    val courses: CourseService,
)

/** Breaks the rule of the beans of `core`, through an interface one of them implements. */
class PersistenceUsingInterface(
    val catalog: CourseCatalog,
)
