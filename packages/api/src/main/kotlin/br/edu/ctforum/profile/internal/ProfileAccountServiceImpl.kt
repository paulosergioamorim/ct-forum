package br.edu.ctforum.profile.internal

import br.edu.ctforum.profile.ProfileAccountService
import br.edu.ctforum.profile.ProfileExportDto
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class ProfileAccountServiceImpl(
    private val profiles: UserProfileRepository,
) : ProfileAccountService {
    @Transactional(readOnly = true)
    override fun export(sub: UUID): ProfileExportDto? =
        profiles.findById(sub).orElse(null)?.let { ProfileExportDto(it.nickname, it.createdAt, it.courseId, it.bannedAt) }

    override fun erase(
        sub: UUID,
        pseudonym: UUID,
    ): Unit = TODO("S3")
}
