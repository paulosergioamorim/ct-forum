package br.edu.ctforum.attachment.http

import br.edu.ctforum.attachment.core.AttachmentService
import br.edu.ctforum.attachment.core.UploadResponse
import br.edu.ctforum.shared.web.subjectId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Positive
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

class CreateAvatarRequest(
    @field:NotNull
    val contentType: String?,
    @field:Schema(description = "Size of the file in bytes")
    @field:NotNull
    @field:Positive
    val size: Long?,
)

/** [avatarUrl] shows the photo until its own expiry; ask the profile again for a new one. */
data class ConfirmedAvatarResponse(
    val avatarUrl: String,
)

@RestController
@Tag(name = "me")
@RequestMapping("/api/v1")
class AvatarController(
    private val attachments: AttachmentService,
) {
    @PostMapping("/me/avatar", produces = ["application/json"])
    @Operation(operationId = "requestAvatarUpload")
    @ResponseStatus(HttpStatus.CREATED)
    @ApiResponse(responseCode = "400", description = "Invalid body (`validation_failed`)")
    @ApiResponse(
        responseCode = "422",
        description = "Not a JPEG, PNG or WebP (`attachment_type_not_allowed`) or above 2 MiB (`attachment_too_large`)",
    )
    fun requestUpload(
        @AuthenticationPrincipal jwt: Jwt,
        @Valid @RequestBody request: CreateAvatarRequest,
    ): UploadResponse = attachments.requestAvatarUpload(jwt.subjectId, requireNotNull(request.contentType), requireNotNull(request.size))

    @PostMapping("/me/avatar/confirm", produces = ["application/json"])
    @Operation(operationId = "confirmAvatarUpload")
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "404", description = "No upload waiting for confirmation (`attachment_not_found`)")
    @ApiResponse(responseCode = "409", description = "Nothing in the storage yet (`attachment_not_uploaded`)")
    @ApiResponse(responseCode = "422", description = "The file is not what was declared (`attachment_content_mismatch`)")
    fun confirm(
        @AuthenticationPrincipal jwt: Jwt,
    ): ConfirmedAvatarResponse = ConfirmedAvatarResponse(attachments.confirmAvatar(jwt.subjectId))

    @DeleteMapping("/me/avatar")
    @Operation(operationId = "removeAvatar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun remove(
        @AuthenticationPrincipal jwt: Jwt,
    ) = attachments.removeAvatar(jwt.subjectId)
}
