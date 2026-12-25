package br.edu.ctforum.notification.core

import br.edu.ctforum.notification.persistence.ModerationNotification
import br.edu.ctforum.notification.persistence.NotificationRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

/** What `notification` holds of one account: what it exports of it and how it erases it (plan lgpd door 1). */
@Service
class NotificationAccountService(
    private val notifications: NotificationRepository,
) {
    /** The notifications [sub] received, without who caused them. A fixed number of statements. */
    @Transactional(readOnly = true)
    fun export(sub: UUID): List<NotificationExportDto> =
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

    /** Deletes the notifications [sub] received or caused. It joins the caller's transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    fun erase(sub: UUID) {
        notifications.deleteOfUser(sub)
    }
}

/** [type] is `REPLY`, `MENTION` or `MODERATION`; [sourceType] is `POST`, `COMMENT` or `MODERATION_ACTION`. [moderationAction] is set only for `MODERATION`. */
data class NotificationExportDto(
    val type: String,
    val sourceType: String,
    val sourceId: UUID,
    val createdAt: Instant,
    val readAt: Instant?,
    val moderationAction: String? = null,
)
