package br.edu.ctforum.notification.internal

import br.edu.ctforum.notification.NotificationAccountService
import br.edu.ctforum.notification.NotificationExportDto
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Service
class NotificationAccountServiceImpl(
    private val notifications: NotificationRepository,
) : NotificationAccountService {
    @Transactional(readOnly = true)
    override fun export(sub: UUID): List<NotificationExportDto> =
        notifications.findByRecipientSubOrderById(sub).map {
            NotificationExportDto(
                it.type.name,
                it.sourceType.name,
                it.sourceId,
                it.createdAt,
                it.readAt,
                (it as? ModerationNotification)?.moderationAction?.name,
            )
        }

    @Transactional(propagation = Propagation.MANDATORY)
    override fun erase(sub: UUID) {
        notifications.deleteOfUser(sub)
    }
}
