package br.edu.ctforum.notification.internal

import br.edu.ctforum.notification.NotificationAccountService
import br.edu.ctforum.notification.NotificationExportDto
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class NotificationAccountServiceImpl : NotificationAccountService {
    override fun export(sub: UUID): List<NotificationExportDto> = TODO("S1")

    override fun erase(sub: UUID): Unit = TODO("S3")
}
