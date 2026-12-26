package br.edu.ctforum.shared.web

import org.springframework.security.oauth2.jwt.Jwt
import java.util.UUID

/** The token's `sub` as a UUID: the key of `user_profile` (AD-006). Keycloak always sets it. */
val Jwt.subjectId: UUID get() = UUID.fromString(requireNotNull(subject))
