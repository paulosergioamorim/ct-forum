package br.edu.ctforum.content

import java.util.UUID

/** Public author: `id` is the Keycloak `sub`. */
data class AuthorResponse(
    val id: UUID,
    val nickname: String,
)
