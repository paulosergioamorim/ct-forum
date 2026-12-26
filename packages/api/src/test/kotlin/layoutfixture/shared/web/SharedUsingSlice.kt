package layoutfixture.shared.web

import layoutfixture.course.core.CourseName
import layoutfixture.shared.error.Problem

/** A partition may use another, so [Problem] is fine; the class of a slice breaks the rule of `shared`. */
class SharedUsingSlice(
    val course: CourseName,
    val problem: Problem,
)
