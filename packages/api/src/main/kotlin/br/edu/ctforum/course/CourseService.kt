package br.edu.ctforum.course

import java.util.UUID

interface CourseService {
    /** 404 `course_not_found` when any of [ids] does not exist; an empty collection passes. One query whatever the size. */
    fun requireAllExist(ids: Collection<UUID>)
}
