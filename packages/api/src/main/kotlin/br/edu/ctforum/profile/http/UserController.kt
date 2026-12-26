package br.edu.ctforum.profile.http

import br.edu.ctforum.attachment.core.AttachmentService
import br.edu.ctforum.profile.core.ProfileService
import com.fasterxml.jackson.annotation.JsonInclude
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

/** What anyone signed in may read of a user. Whether the user is banned is not part of it. */
data class UserProfileResponse(
    val id: UUID,
    val nickname: String,
    val courseId: UUID?,
    val about: String?,
    val bio: String?,
    /** A url valid for 5 minutes; absent when the user has no photo. */
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    val avatarUrl: String?,
    val createdAt: Instant,
)

@RestController
@Tag(name = "users")
@RequestMapping("/api/v1")
class UserController(
    private val profiles: ProfileService,
    private val attachments: AttachmentService,
) {
    @GetMapping("/users/{id}", produces = ["application/json"])
    @Operation(operationId = "getUser")
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "404", description = "Unknown user, or the pseudonym of a deleted account (`user_not_found`)")
    fun user(
        @PathVariable id: UUID,
    ): UserProfileResponse {
        val profile = profiles.requireVisible(id)
        return UserProfileResponse(
            profile.sub,
            profile.nickname,
            profile.courseId,
            profile.about,
            profile.bio,
            attachments.avatarUrls(setOf(profile.sub))[profile.sub],
            profile.createdAt,
        )
    }
}
