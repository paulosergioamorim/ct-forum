package br.edu.ctforum.profile.core

import java.util.UUID

/** What other slices may know about a profile. */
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
