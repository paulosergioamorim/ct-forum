package br.edu.ctforum.course.internal

import java.util.UUID

/** A course as the routes answer it. */
data class CourseDto(
    val id: UUID,
    val name: String,
)
