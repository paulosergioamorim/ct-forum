package br.edu.ctforum.moderation.internal

import br.edu.ctforum.moderation.ModerationAccountService
import br.edu.ctforum.moderation.ModerationExportDto
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class ModerationAccountServiceImpl : ModerationAccountService {
    override fun export(
        sub: UUID,
        postIds: Collection<UUID>,
        commentIds: Collection<UUID>,
    ): ModerationExportDto = TODO("S1")

    override fun erase(
        sub: UUID,
        pseudonym: UUID,
    ): Unit = TODO("S3")
}
