package br.edu.ctforum.profile.internal

import br.edu.ctforum.profile.ProfileAccountService
import br.edu.ctforum.profile.ProfileExportDto
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class ProfileAccountServiceImpl : ProfileAccountService {
    override fun export(sub: UUID): ProfileExportDto? = TODO("S1")

    override fun erase(
        sub: UUID,
        pseudonym: UUID,
    ): Unit = TODO("S3")
}
