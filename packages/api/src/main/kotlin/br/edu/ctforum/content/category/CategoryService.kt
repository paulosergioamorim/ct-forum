package br.edu.ctforum.content.category

import br.edu.ctforum.content.category.internal.Category
import br.edu.ctforum.content.category.internal.CategoryRepository
import br.edu.ctforum.shared.ApiException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class CategoryService(
    private val categories: CategoryRepository,
) {
    @Transactional(readOnly = true)
    fun exists(id: UUID): Boolean = categories.existsById(id)

    fun list(): List<CategoryResponse> = categories.findAllOrdered().map { it.toResponse() }

    /** Name before slug when both are taken. The unique indexes still decide a race between two admins. */
    fun create(
        name: String,
        slug: String,
        description: String,
    ): CategoryResponse {
        if (categories.nameExists(name, null)) throw nameTaken()
        if (categories.slugExists(slug)) throw slugTaken()
        return try {
            categories.saveAndFlush(Category(name, slug, description)).toResponse()
        } catch (e: DataIntegrityViolationException) {
            throw if (e.message.orEmpty().contains("category_slug_lower_uk")) slugTaken() else nameTaken()
        }
    }

    /** The slug is immutable (plan assumption): it is not a parameter. A `null` field is left as it is. */
    fun update(
        id: UUID,
        name: String?,
        description: String?,
    ): CategoryResponse {
        val category = categories.findById(id).orElseThrow { categoryNotFound() }
        if (name != null) {
            if (categories.nameExists(name, id)) throw nameTaken()
            category.name = name
        }
        if (description != null) category.description = description
        return try {
            categories.saveAndFlush(category).toResponse()
        } catch (e: DataIntegrityViolationException) {
            throw nameTaken()
        }
    }

    private fun nameTaken() = ApiException(HttpStatus.CONFLICT, "category_name_taken", "A category with this name already exists.")

    private fun slugTaken() = ApiException(HttpStatus.CONFLICT, "category_slug_taken", "A category with this slug already exists.")
}

fun categoryNotFound() = ApiException(HttpStatus.NOT_FOUND, "category_not_found", "Category not found.")

private fun Category.toResponse() = CategoryResponse(requireNotNull(id), name, slug, description)
