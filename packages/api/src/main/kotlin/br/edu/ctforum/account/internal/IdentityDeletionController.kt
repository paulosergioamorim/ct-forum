package br.edu.ctforum.account.internal

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

data class PendingIdentityDeletionResponse(
    @field:Schema(description = "The id of the user in Keycloak")
    val sub: UUID,
    @field:Schema(description = "When the account was erased in the API")
    val erasedAt: Instant,
    @field:Schema(description = "The page of the user in the Keycloak admin console")
    val consoleUrl: String,
)

/** The erased accounts whose Keycloak user is still to be deleted, the longest waiting first. */
data class PendingIdentityDeletionsResponse(
    val items: List<PendingIdentityDeletionResponse>,
)

/** For `ADMIN` only (`SecurityConfig`). */
@RestController
@Tag(name = "admin")
@RequestMapping("/api/v1")
class IdentityDeletionController(
    private val identities: IdentityDeletionService,
) {
    @GetMapping("/admin/account-deletions", produces = ["application/json"])
    @Operation(operationId = "listPendingIdentityDeletions")
    @ResponseStatus(HttpStatus.OK)
    fun pending(): PendingIdentityDeletionsResponse = identities.pending()

    @PostMapping("/admin/account-deletions/{sub}/confirmation")
    @Operation(operationId = "confirmIdentityDeletion")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @ApiResponse(responseCode = "404", description = "No request (`deletion_not_requested`)")
    @ApiResponse(responseCode = "409", description = "The account is not erased yet (`deletion_not_erased`)")
    fun confirmIdentityDeletion(
        @PathVariable sub: UUID,
    ) = identities.confirm(sub)
}
