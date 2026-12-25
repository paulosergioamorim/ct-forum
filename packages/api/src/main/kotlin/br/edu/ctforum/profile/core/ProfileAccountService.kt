package br.edu.ctforum.profile.core

import br.edu.ctforum.profile.persistence.UserProfileRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.util.UUID

/** What `profile` holds of one account: what it exports of it and how it erases it (plan lgpd door 1). */
@Service
class ProfileAccountService(
    private val profiles: UserProfileRepository,
    private val clock: Clock,
) {
    /** The profile of [sub], or `null` when it has none. */
    @Transactional(readOnly = true)
    fun export(sub: UUID): ProfileExportDto? =
        profiles.findById(sub).orElse(null)?.let { ProfileExportDto(it.nickname, it.createdAt, it.courseId, it.bannedAt, it.about, it.bio) }

    /**
     * Retires the nickname of [sub], removes its profile and makes sure [pseudonym] has the profile of a deleted
     * account. Safe to run again with the same pair. It joins the caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun erase(
        sub: UUID,
        pseudonym: UUID,
    ) {
        profiles.retireNickname(sub)
        profiles.deleteBySub(sub)
        profiles.insertDeletedIfAbsent(pseudonym, DELETED_NICKNAME, clock.instant())
    }
}

data class ProfileExportDto(
    val nickname: String,
    val createdAt: Instant,
    val courseId: UUID?,
    val bannedAt: Instant?,
    val about: String?,
    val bio: String?,
)

/** What every deleted account is shown as. No user can take it: a nickname has no space. */
private const val DELETED_NICKNAME = "usuário removido"
