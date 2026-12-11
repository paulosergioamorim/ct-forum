package br.edu.ctforum.profile.internal

import br.edu.ctforum.profile.ProfileAccountService
import br.edu.ctforum.profile.ProfileExportDto
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

@Service
class ProfileAccountServiceImpl(
    private val profiles: UserProfileRepository,
    private val clock: Clock,
) : ProfileAccountService {
    @Transactional(readOnly = true)
    override fun export(sub: UUID): ProfileExportDto? =
        profiles.findById(sub).orElse(null)?.let { ProfileExportDto(it.nickname, it.createdAt, it.courseId, it.bannedAt, it.about, it.bio) }

    @Transactional(propagation = Propagation.MANDATORY)
    override fun erase(
        sub: UUID,
        pseudonym: UUID,
    ) {
        profiles.retireNickname(sub)
        profiles.deleteBySub(sub)
        profiles.insertDeletedIfAbsent(pseudonym, DELETED_NICKNAME, clock.instant())
    }
}

/** What every deleted account is shown as. No user can take it: a nickname has no space. */
private const val DELETED_NICKNAME = "usuário removido"
