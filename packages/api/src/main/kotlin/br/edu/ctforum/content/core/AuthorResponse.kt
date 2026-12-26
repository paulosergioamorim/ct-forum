package br.edu.ctforum.content.core

import com.fasterxml.jackson.annotation.JsonInclude
import java.util.UUID

/** Public author: `id` is the Keycloak `sub`. */
data class AuthorResponse(
    val id: UUID,
    val nickname: String,
    /** A url valid for 5 minutes; absent when the user has no photo. */
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    val avatarUrl: String? = null,
)
