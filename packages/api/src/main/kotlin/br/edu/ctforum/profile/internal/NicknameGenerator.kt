package br.edu.ctforum.profile.internal

import java.util.UUID

object NicknameGenerator {
    const val MAX_LENGTH = 30
    private const val SUFFIX_LENGTH = 4
    private val invalid = Regex("[^a-z0-9_]")

    /** `preferred_username` lowercased, anything outside [a-z0-9_] replaced by `_`, cut to 30. */
    fun base(
        preferredUsername: String?,
        sub: UUID,
    ): String {
        val cleaned =
            preferredUsername
                ?.trim()
                ?.lowercase()
                ?.replace(invalid, "_")
                .orEmpty()
        return if (cleaned.isEmpty()) "user_${sub.toString().take(8)}" else cleaned.take(MAX_LENGTH)
    }

    /** Used when the base nickname is taken: `_` plus the first 4 chars of the sub, still <= 30 chars. */
    fun withSuffix(
        base: String,
        sub: UUID,
    ): String = base.take(MAX_LENGTH - SUFFIX_LENGTH - 1) + "_" + sub.toString().take(SUFFIX_LENGTH)
}
