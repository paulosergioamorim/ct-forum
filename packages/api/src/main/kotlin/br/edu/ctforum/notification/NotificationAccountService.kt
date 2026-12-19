package br.edu.ctforum.notification

import java.time.Instant
import java.util.UUID

/** What `notification` holds of one account: what it exports of it and how it erases it (plan lgpd door 1). */
interface NotificationAccountService {
    /** The notifications [sub] received, without who caused them. A fixed number of statements. */
    fun export(sub: UUID): List<NotificationExportDto>

    /** Deletes the notifications [sub] received or caused. It joins the caller's transaction. */
    fun erase(sub: UUID)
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
