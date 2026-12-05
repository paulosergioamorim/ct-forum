package br.edu.ctforum.content.internal

import br.edu.ctforum.content.ContentAccountService
import br.edu.ctforum.content.ContentExportDto
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class ContentAccountServiceImpl : ContentAccountService {
    override fun export(sub: UUID): ContentExportDto = TODO("S1")

    override fun erase(
        sub: UUID,
        pseudonym: UUID,
        eraseContent: Boolean,
    ): Unit = TODO("S3")
}
