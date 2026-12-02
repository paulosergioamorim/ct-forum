package br.edu.ctforum.content.category

import br.edu.ctforum.content.ContentPolicy
import br.edu.ctforum.content.category.internal.Category
import br.edu.ctforum.content.category.internal.CategoryCourse
import br.edu.ctforum.content.category.internal.CategoryCourseRepository
import br.edu.ctforum.content.category.internal.CategoryRepository
import br.edu.ctforum.profile.CourseService
import br.edu.ctforum.profile.ProfileService
import br.edu.ctforum.shared.ApiException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class CategoryService(
    private val categories: CategoryRepository,
    private val allowed: CategoryCourseRepository,
    private val courses: CourseService,
    private val profiles: ProfileService,
) {
    @Transactional(readOnly = true)
    fun exists(id: UUID): Boolean = categories.existsById(id)

    /** Two queries whatever the number of categories: the categories, then every allowed course in one batch. */
    @Transactional(readOnly = true)
    fun list(): List<CategoryResponse> {
        val all = categories.findAllOrdered()
        val byCategory = allowedCourses(all.map { it.getId() })
        return all.map { it.toResponse(byCategory[it.getId()].orEmpty()) }
    }

    /**
     * Guard of every write that contributes to [categoryId] (post, comment, vote; criteria 27-29, 32): in an open
     * category, or for staff, nothing is read but the allowed list; otherwise the actor's course is read through
     * `ProfileService` and [ContentPolicy.requireCourseAllowed] decides. The category must exist (checked by the caller).
     */
    @Transactional(readOnly = true)
    fun requireCanContribute(
        categoryId: UUID,
        actorSub: UUID,
        isStaff: Boolean,
    ) {
        val allowedIds = allowed.findByCategoryIdIn(listOf(categoryId)).map { it.courseId }.toSet()
        if (allowedIds.isEmpty() || isStaff) return
        // Staff returned above, so the policy always judges a non-staff actor here.
        ContentPolicy.requireCourseAllowed(allowedIds, profiles.findDtos(setOf(actorSub))[actorSub]?.courseId, isStaff = false)
    }

    /** Name before slug when both are taken. The unique indexes still decide a race between two admins. */
    @Transactional
    fun create(
        name: String,
        slug: String,
        description: String,
        allowedCourseIds: List<UUID>?,
    ): CategoryResponse {
        val wanted = allowedCourseIds.orEmpty().toSet()
        courses.requireAllExist(wanted)
        if (categories.nameExists(name, null)) throw nameTaken()
        if (categories.slugExists(slug)) throw slugTaken()
        val saved =
            try {
                categories.saveAndFlush(Category(name, slug, description))
            } catch (e: DataIntegrityViolationException) {
                throw if (e.message.orEmpty().contains("category_slug_lower_uk")) slugTaken() else nameTaken()
            }
        replaceAllowed(saved.getId(), wanted)
        return saved.toResponse(wanted)
    }

    /**
     * The slug is immutable (plan assumption): it is not a parameter. A `null` field is left as it is; for
     * [allowedCourseIds] `null` keeps the list, `[]` opens the category and a list replaces it (criterion 25). Unknown
     * courses are refused before anything is written (criterion 26).
     */
    @Transactional
    fun update(
        id: UUID,
        name: String?,
        description: String?,
        allowedCourseIds: List<UUID>?,
    ): CategoryResponse {
        val category = categories.findById(id).orElseThrow { categoryNotFound() }
        allowedCourseIds?.let { courses.requireAllExist(it) }
        if (name != null) {
            if (categories.nameExists(name, id)) throw nameTaken()
            category.name = name
        }
        if (description != null) category.description = description
        val saved =
            try {
                categories.saveAndFlush(category)
            } catch (e: DataIntegrityViolationException) {
                throw nameTaken()
            }
        if (allowedCourseIds != null) replaceAllowed(id, allowedCourseIds.toSet())
        return saved.toResponse(allowedCourses(listOf(id))[id].orEmpty())
    }

    private fun replaceAllowed(
        categoryId: UUID,
        wanted: Set<UUID>,
    ) {
        allowed.deleteAllByCategory(categoryId)
        allowed.saveAll(wanted.map { CategoryCourse(categoryId, it) })
        allowed.flush()
    }

    private fun allowedCourses(categoryIds: Collection<UUID>): Map<UUID, Set<UUID>> =
        if (categoryIds.isEmpty()) {
            emptyMap()
        } else {
            allowed.findByCategoryIdIn(categoryIds).groupBy({ it.categoryId }, { it.courseId }).mapValues { it.value.toSet() }
        }

    private fun nameTaken() = ApiException(HttpStatus.CONFLICT, "category_name_taken", "A category with this name already exists.")

    private fun slugTaken() = ApiException(HttpStatus.CONFLICT, "category_slug_taken", "A category with this slug already exists.")
}

fun categoryNotFound() = ApiException(HttpStatus.NOT_FOUND, "category_not_found", "Category not found.")

private fun Category.toResponse(allowedCourseIds: Set<UUID>) = CategoryResponse(getId(), name, slug, description, allowedCourseIds.sorted())
