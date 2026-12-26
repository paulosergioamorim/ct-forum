package br.edu.ctforum.content.category.persistence

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.IdClass
import jakarta.persistence.Table
import java.io.Serializable
import java.util.UUID

data class CategoryCourseId(
    var categoryId: UUID = UUID(0, 0),
    var courseId: UUID = UUID(0, 0),
) : Serializable

/** One course allowed to write in a category; both sides are plain ids (AD-021). */
@Entity
@Table(name = "category_course")
@IdClass(CategoryCourseId::class)
class CategoryCourse(
    @Id
    @Column(name = "category_id", nullable = false, updatable = false)
    var categoryId: UUID,
    @Id
    @Column(name = "course_id", nullable = false, updatable = false)
    var courseId: UUID,
)
