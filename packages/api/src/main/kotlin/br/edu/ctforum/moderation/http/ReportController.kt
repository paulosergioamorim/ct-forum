package br.edu.ctforum.moderation.http

import br.edu.ctforum.moderation.core.ReportReason
import br.edu.ctforum.moderation.core.ReportService
import br.edu.ctforum.shared.web.subjectId
import com.fasterxml.jackson.annotation.JsonProperty
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** `details` is trimmed before the length rule applies (AD-013); blank details count as absent. */
class ReportRequest(
    @JsonProperty("reason") reason: ReportReason?,
    @JsonProperty("details") details: String?,
) {
    @field:NotNull
    val reason: ReportReason? = reason

    @field:Size(max = 300)
    val details: String? = details?.trim()?.ifEmpty { null }
}

@RestController
@RequestMapping("/api/v1")
class ReportController(
    private val reports: ReportService,
) {
    @PostMapping("/posts/{id}/reports", consumes = ["application/json"])
    @Operation(operationId = "reportPost", tags = ["posts"])
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "400", description = "Missing or unknown `reason`, or `details` over 300 (code `validation_failed`)")
    @ApiResponse(responseCode = "403", description = "Own post (`cannot_report_own`) or banned (`user_banned`)")
    @ApiResponse(responseCode = "404", description = "Unknown post (code `post_not_found`)")
    @ApiResponse(
        responseCode = "409",
        description = "Post deleted or removed (`content_removed`) or already reported by you (`already_reported`)",
    )
    fun reportPost(
        @PathVariable id: UUID,
        @AuthenticationPrincipal jwt: Jwt,
        @Valid @RequestBody request: ReportRequest,
    ) = reports.reportPost(jwt.subjectId, id, requireNotNull(request.reason), request.details)

    @PostMapping("/comments/{id}/reports", consumes = ["application/json"])
    @Operation(operationId = "reportComment", tags = ["comments"])
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "400", description = "Missing or unknown `reason`, or `details` over 300 (code `validation_failed`)")
    @ApiResponse(responseCode = "403", description = "Own comment (`cannot_report_own`) or banned (`user_banned`)")
    @ApiResponse(responseCode = "404", description = "Unknown comment (code `comment_not_found`)")
    @ApiResponse(
        responseCode = "409",
        description = "Comment deleted or removed (`content_removed`) or already reported by you (`already_reported`)",
    )
    fun reportComment(
        @PathVariable id: UUID,
        @AuthenticationPrincipal jwt: Jwt,
        @Valid @RequestBody request: ReportRequest,
    ) = reports.reportComment(jwt.subjectId, id, requireNotNull(request.reason), request.details)
}
