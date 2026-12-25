package br.edu.ctforum.profile.core

import java.time.Instant
import java.util.UUID

/** What anyone signed in may read of a profile. Whether the user is banned is not part of it. */
data class VisibleProfileDto(
    val sub: UUID,
    val nickname: String,
    val courseId: UUID?,
    val about: String?,
    val bio: String?,
    val createdAt: Instant,
)
