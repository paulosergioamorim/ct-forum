package br.edu.ctforum.account.http

import br.edu.ctforum.account.core.IdentityDeletionService
import br.edu.ctforum.account.core.PendingIdentityDeletionsResponse
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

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
