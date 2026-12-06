package br.edu.ctforum.content.category.internal

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

data class CategoryResponse(
    val id: UUID,
    val name: String,
    val slug: String,
    val description: String,
    /** Courses allowed to write here; empty means open to every course. */
    val allowedCourseIds: List<UUID>,
)

/** Text fields are trimmed before the length rules apply (plan assumption "após trim"). */
class CreateCategoryRequest(
    name: String?,
    @field:NotNull
    @field:Size(min = 3, max = 60)
    @field:Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$")
    val slug: String?,
    description: String?,
    /** Absent or `[]` means open to every course. */
    val allowedCourseIds: List<UUID>?,
) {
    @field:NotNull
    @field:Size(min = 3, max = 60)
    val name: String? = name?.trim()

    @field:Size(max = 300)
    val description: String? = description?.trim()
}

/** `slug` is not accepted: Jackson ignores it, so it never reaches the service. */
class UpdateCategoryRequest(
    name: String?,
    description: String?,
    /** Absent keeps the list; `[]` opens the category; a list replaces the old one. */
    val allowedCourseIds: List<UUID>?,
) {
    @field:Size(min = 3, max = 60)
    val name: String? = name?.trim()

    @field:Size(max = 300)
    val description: String? = description?.trim()
}

@RestController
@Tag(name = "categories")
@RequestMapping("/api/v1")
class CategoryController(
    private val categories: CategoryServiceImpl,
) {
    @GetMapping("/categories", produces = ["application/json"])
    @Operation(operationId = "listCategories")
    @ResponseStatus(HttpStatus.OK)
    fun list(): List<CategoryResponse> = categories.list()

    @PostMapping("/categories", produces = ["application/json"])
    @Operation(operationId = "createCategory")
    @ApiResponse(responseCode = "400", description = "Invalid body (code `validation_failed`)")
    @ApiResponse(responseCode = "404", description = "Unknown course in `allowedCourseIds` (code `course_not_found`)")
    @ApiResponse(responseCode = "409", description = "Name or slug already exists (`category_name_taken`, `category_slug_taken`)")
    @ResponseStatus(HttpStatus.CREATED)
    fun create(
        @Valid @RequestBody request: CreateCategoryRequest,
    ): CategoryResponse =
        categories.create(
            requireNotNull(request.name),
            requireNotNull(request.slug),
            request.description.orEmpty(),
            request.allowedCourseIds,
        )

    @PatchMapping("/categories/{id}", produces = ["application/json"])
    @Operation(operationId = "updateCategory")
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "400", description = "Invalid body (code `validation_failed`)")
    @ApiResponse(responseCode = "404", description = "Unknown category (`category_not_found`) or course (`course_not_found`)")
    @ApiResponse(responseCode = "409", description = "Name already exists (code `category_name_taken`)")
    fun update(
        @PathVariable id: UUID,
        @Valid @RequestBody request: UpdateCategoryRequest,
    ): CategoryResponse = categories.update(id, request.name, request.description, request.allowedCourseIds)
}
