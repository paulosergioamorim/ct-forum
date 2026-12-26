package br.edu.ctforum.course.http

import br.edu.ctforum.course.core.CourseDto
import br.edu.ctforum.course.core.CourseService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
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

/** The name is trimmed before the length rule applies (AD-013). */
class CourseRequest(
    name: String?,
) {
    @field:NotNull
    @field:Size(min = 3, max = 80)
    val name: String? = name?.trim()
}

@RestController
@Tag(name = "courses")
@RequestMapping("/api/v1")
class CourseController(
    private val courses: CourseService,
) {
    @GetMapping("/courses", produces = ["application/json"])
    @Operation(operationId = "listCourses")
    @ResponseStatus(HttpStatus.OK)
    fun list(): List<CourseDto> = courses.list()

    @PostMapping("/courses", produces = ["application/json"])
    @Operation(operationId = "createCourse")
    @ResponseStatus(HttpStatus.CREATED)
    @ApiResponse(responseCode = "400", description = "Invalid body (code `validation_failed`)")
    @ApiResponse(responseCode = "403", description = "Not an admin (`forbidden`) or banned (`user_banned`)")
    @ApiResponse(responseCode = "409", description = "Name already exists (code `course_name_taken`)")
    fun create(
        @Valid @RequestBody request: CourseRequest,
    ): CourseDto = courses.create(requireNotNull(request.name))

    @PatchMapping("/courses/{id}", produces = ["application/json"])
    @Operation(operationId = "updateCourse")
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "400", description = "Invalid body (code `validation_failed`)")
    @ApiResponse(responseCode = "403", description = "Not an admin (`forbidden`) or banned (`user_banned`)")
    @ApiResponse(responseCode = "404", description = "Unknown course (code `course_not_found`)")
    @ApiResponse(responseCode = "409", description = "Name already exists (code `course_name_taken`)")
    fun rename(
        @PathVariable id: UUID,
        @Valid @RequestBody request: CourseRequest,
    ): CourseDto = courses.rename(id, requireNotNull(request.name))
}
