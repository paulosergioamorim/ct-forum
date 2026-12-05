package br.edu.ctforum.profile

import java.util.UUID

/** What other modules may know about a course. */
data class CourseDto(
    val id: UUID,
    val name: String,
)
