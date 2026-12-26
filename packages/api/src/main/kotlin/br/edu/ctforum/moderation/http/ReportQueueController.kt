package br.edu.ctforum.moderation.http

import br.edu.ctforum.moderation.core.CaseStatus
import br.edu.ctforum.moderation.core.ReportCaseResponse
import br.edu.ctforum.moderation.core.ReportOutcome
import br.edu.ctforum.moderation.core.ReportQueueService
import br.edu.ctforum.shared.paging.CursorPage
import br.edu.ctforum.shared.web.subjectId
import com.fasterxml.jackson.annotation.JsonProperty
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** `reason` is trimmed (AD-013); it is required, 3-300 characters, only for `ACTIONED` and ignored for `DISMISSED`. */
class ResolutionRequest(
    @JsonProperty("outcome") outcome: ReportOutcome?,
    @JsonProperty("reason") reason: String?,
) {
    @field:NotNull
    val outcome: ReportOutcome? = outcome

    val reason: String? = reason?.trim()
}

@RestController
@Tag(name = "moderation")
@RequestMapping("/api/v1")
class ReportQueueController(
    private val queue: ReportQueueService,
) {
    @GetMapping("/moderation/reports", produces = ["application/json"])
    @Operation(operationId = "listReportCases")
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "400", description = "Bad `status` or `limit` (`validation_failed`) or a bad cursor (`invalid_cursor`)")
    fun list(
        @Parameter(schema = Schema(allowableValues = ["OPEN", "RESOLVED"], defaultValue = "OPEN"))
        @RequestParam(required = false) status: String?,
        @RequestParam(required = false) cursor: String?,
        @Parameter(schema = Schema(type = "integer", format = "int32", minimum = "1", maximum = "50", defaultValue = "20"))
        @RequestParam(required = false) limit: Int?,
    ): CursorPage<ReportCaseResponse> = queue.list(CaseStatus.parse(status), cursor, limit)

    @PostMapping("/moderation/reports/{id}/resolution", consumes = ["application/json"])
    @Operation(operationId = "resolveReportCase")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(
        responseCode = "400",
        description = "Missing or unknown `outcome`, or `ACTIONED` without a valid `reason` (`validation_failed`)",
    )
    @ApiResponse(responseCode = "403", description = "Not a moderator (`forbidden`) or banned (`user_banned`)")
    @ApiResponse(responseCode = "404", description = "Unknown report (code `report_not_found`)")
    @ApiResponse(
        responseCode = "409",
        description = "Already resolved (`report_already_resolved`) or the target is no longer active (`content_removed`)",
    )
    fun resolve(
        @PathVariable id: UUID,
        @AuthenticationPrincipal jwt: Jwt,
        @Valid @RequestBody request: ResolutionRequest,
    ) = queue.resolve(jwt.subjectId, id, requireNotNull(request.outcome), request.reason)
}
