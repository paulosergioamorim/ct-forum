package br.edu.ctforum.attachment.internal

import br.edu.ctforum.shared.web.isStaff
import br.edu.ctforum.shared.web.subjectId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

/** A name without path separators or control characters. */
private const val FILE_NAME = "[^/\\\\\\p{Cc}]*"

/** The file name is trimmed before the rules apply (AD-013). */
class CreateAttachmentRequest(
    fileName: String?,
    contentType: String?,
    size: Long?,
) {
    @field:NotNull
    @field:Size(min = 1, max = 255)
    @field:Pattern(regexp = FILE_NAME, message = "must not hold slashes, backslashes or control characters")
    val fileName: String? = fileName?.trim()

    @field:NotNull
    val contentType: String? = contentType

    @field:Schema(description = "Size of the file in bytes")
    @field:NotNull
    @field:Positive
    val size: Long? = size
}

/** The description is trimmed before the rules apply; blank is none. */
class UpdateAttachmentRequest(
    altText: String?,
) {
    @field:Schema(description = "What an image shows, for those who cannot see it; kept only for an image, blank is none")
    @field:Size(max = 300)
    val altText: String? = altText?.trim()?.ifEmpty { null }
}

/** Send the bytes with `PUT` to [uploadUrl], with [uploadHeaders], before [expiresAt]; then confirm. */
data class UploadResponse(
    val id: UUID,
    val uploadUrl: String,
    val uploadHeaders: Map<String, String>,
    val expiresAt: Instant,
)

data class ConfirmedAttachmentResponse(
    val id: UUID,
    val fileName: String,
    val contentType: String,
    val size: Long,
)

@RestController
@Tag(name = "attachments")
@RequestMapping("/api/v1")
class AttachmentController(
    private val attachments: AttachmentServiceImpl,
) {
    @PostMapping("/attachments", produces = ["application/json"])
    @Operation(operationId = "requestAttachmentUpload")
    @ResponseStatus(HttpStatus.CREATED)
    @ApiResponse(responseCode = "400", description = "Invalid body (`validation_failed`)")
    @ApiResponse(responseCode = "403", description = "Banned (`user_banned`)")
    @ApiResponse(
        responseCode = "422",
        description = "Type not accepted (`attachment_type_not_allowed`) or file above the limit of its type (`attachment_too_large`)",
    )
    fun requestUpload(
        @AuthenticationPrincipal jwt: Jwt,
        authentication: Authentication,
        @Valid @RequestBody request: CreateAttachmentRequest,
    ): UploadResponse =
        attachments.requestUpload(
            jwt.subjectId,
            requireNotNull(request.fileName),
            requireNotNull(request.contentType),
            requireNotNull(request.size),
            authentication.isStaff(),
        )

    @PatchMapping("/attachments/{id}")
    @Operation(operationId = "describeAttachment")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "400", description = "Invalid body (`validation_failed`)")
    @ApiResponse(responseCode = "403", description = "Banned (`user_banned`)")
    @ApiResponse(responseCode = "404", description = "Unknown or someone else's (`attachment_not_found`)")
    @ApiResponse(responseCode = "422", description = "Already on a post (`attachment_not_usable`)")
    fun describe(
        @PathVariable id: UUID,
        @AuthenticationPrincipal jwt: Jwt,
        @Valid @RequestBody request: UpdateAttachmentRequest,
    ) = attachments.describe(id, jwt.subjectId, request.altText)

    @PostMapping("/attachments/{id}/confirm", produces = ["application/json"])
    @Operation(operationId = "confirmAttachmentUpload")
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "403", description = "Banned (`user_banned`)")
    @ApiResponse(responseCode = "404", description = "Unknown or someone else's (`attachment_not_found`)")
    @ApiResponse(responseCode = "409", description = "Nothing in the storage yet (`attachment_not_uploaded`)")
    @ApiResponse(responseCode = "422", description = "The file is not what was declared (`attachment_content_mismatch`)")
    fun confirm(
        @PathVariable id: UUID,
        @AuthenticationPrincipal jwt: Jwt,
    ): ConfirmedAttachmentResponse = attachments.confirm(id, jwt.subjectId)
}
