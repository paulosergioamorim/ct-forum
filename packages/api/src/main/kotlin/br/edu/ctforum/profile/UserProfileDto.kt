package br.edu.ctforum.profile

import java.util.UUID

/** What other modules may know about a profile. The entity stays in `profile.internal`. */
data class UserProfileDto(
    val sub: UUID,
    val nickname: String,
    val banned: Boolean,
    val courseId: UUID?,
    val about: String? = null,
    val bio: String? = null,
    /** The author a deleted account left: its `sub` is a pseudonym that no account owns. */
    val deleted: Boolean = false,
)
