package br.edu.ctforum.account.internal

import br.edu.ctforum.account.core.AccountDeletionService
import br.edu.ctforum.shared.web.subjectId
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant

data class CreateDeletionRequest(
    @field:Schema(description = "The caller's current nickname, in any letter case, to confirm the request")
    @field:NotNull
    val nickname: String?,
    @field:Schema(description = "Whether the text of the caller's posts and comments is erased too; `false` when omitted")
    val eraseContent: Boolean?,
)

/** The account is erased from [effectiveAt] on; until then the request can be cancelled. */
data class DeletionResponse(
    val requestedAt: Instant,
    val effectiveAt: Instant,
    val eraseContent: Boolean,
)

/** A banned user may use these routes too (plan lgpd criterion 11). */
@RestController
@Tag(name = "me")
@RequestMapping("/api/v1")
class AccountDeletionController(
    private val deletions: AccountDeletionService,
) {
    @PostMapping("/me/deletion", consumes = ["application/json"], produces = ["application/json"])
    @Operation(operationId = "requestAccountDeletion")
    @ResponseStatus(HttpStatus.CREATED)
    @ApiResponse(responseCode = "400", description = "Invalid body (`validation_failed`)")
    @ApiResponse(responseCode = "409", description = "Already requested (`deletion_already_requested`)")
    @ApiResponse(responseCode = "422", description = "Not the caller's nickname (`nickname_mismatch`)")
    fun request(
        @AuthenticationPrincipal jwt: Jwt,
        @Valid @RequestBody request: CreateDeletionRequest,
    ): DeletionResponse = deletions.request(jwt.subjectId, requireNotNull(request.nickname), request.eraseContent ?: false)

    @GetMapping("/me/deletion", produces = ["application/json"])
    @Operation(operationId = "getAccountDeletion")
    @ResponseStatus(HttpStatus.OK)
    @ApiResponse(responseCode = "404", description = "No request (`deletion_not_requested`)")
    fun find(
        @AuthenticationPrincipal jwt: Jwt,
    ): DeletionResponse = deletions.find(jwt.subjectId)

    @DeleteMapping("/me/deletion")
    @Operation(operationId = "cancelAccountDeletion")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "404", description = "No request (`deletion_not_requested`)")
    @ApiResponse(responseCode = "409", description = "The account is already erased (`deletion_in_progress`)")
    fun cancel(
        @AuthenticationPrincipal jwt: Jwt,
    ) = deletions.cancel(jwt.subjectId)
}
