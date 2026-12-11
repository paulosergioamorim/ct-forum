package br.edu.ctforum.profile

import java.time.Instant
import java.util.UUID

/** What `profile` holds of one account: what it exports of it and how it erases it (plan lgpd door 1). */
interface ProfileAccountService {
    /** The profile of [sub], or `null` when it has none. */
    fun export(sub: UUID): ProfileExportDto?

    /**
     * Retires the nickname of [sub], removes its profile and makes sure [pseudonym] has the profile of a deleted
     * account. Safe to run again with the same pair. It joins the caller's transaction.
     */
    fun erase(
        sub: UUID,
        pseudonym: UUID,
    )
}

data class ProfileExportDto(
    val nickname: String,
    val createdAt: Instant,
    val courseId: UUID?,
    val bannedAt: Instant?,
    val about: String?,
    val bio: String?,
)
