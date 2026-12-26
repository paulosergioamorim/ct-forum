package layoutfixture.course.client

import layoutfixture.course.http.CourseController

class CourseClient

/** Breaks the rule of `http`: `client` uses it. */
class ClientUsingHttp(
    val controller: CourseController,
)
