package br.edu.ctforum.profile

import java.util.UUID

/** What other modules may know about a profile. The entity stays in `profile.internal`. */
data class UserProfileDto(
    val sub: UUID,
    val nickname: String,
    val banned: Boolean,
    val courseId: UUID?,
)
