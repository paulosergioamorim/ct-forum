package br.edu.ctforum.account.core

import io.swagger.v3.oas.annotations.media.Schema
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
