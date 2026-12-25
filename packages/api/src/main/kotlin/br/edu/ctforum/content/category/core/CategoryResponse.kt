package br.edu.ctforum.content.category.core

import java.util.UUID

data class CategoryResponse(
    val id: UUID,
    val name: String,
    val slug: String,
    val description: String,
    /** Courses allowed to write here; empty means open to every course. */
    val allowedCourseIds: List<UUID>,
)
