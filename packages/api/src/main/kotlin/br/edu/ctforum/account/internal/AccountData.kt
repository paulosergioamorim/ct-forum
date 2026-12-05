package br.edu.ctforum.account.internal

import br.edu.ctforum.content.ContentAccountService
import br.edu.ctforum.content.ContentExportDto
import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.moderation.ModerationAccountService
import br.edu.ctforum.moderation.ModerationExportDto
import br.edu.ctforum.notification.NotificationAccountService
import br.edu.ctforum.notification.NotificationExportDto
import br.edu.ctforum.profile.ProfileAccountService
import br.edu.ctforum.profile.ProfileExportDto
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** What every module holds of one account. */
data class HeldData(
    val profile: ProfileExportDto?,
    val content: ContentExportDto,
    val moderation: ModerationExportDto,
    val notifications: List<NotificationExportDto>,
)

/** Asks each module for what it holds of an account (plan lgpd door 1). */
@Component
class AccountData(
    private val profiles: ProfileAccountService,
    private val content: ContentAccountService,
    private val moderation: ModerationAccountService,
    private val notifications: NotificationAccountService,
) {
    @Transactional(readOnly = true)
    fun of(sub: UUID): HeldData {
        val written = content.export(sub)
        return HeldData(
            profiles.export(sub),
            written,
            // Only removed content has a removal to export (the state is final), which keeps the id lists short.
            moderation.export(
                sub,
                written.posts.filter { it.status == ContentStatus.REMOVED_BY_MODERATOR }.map { it.id },
                written.comments.filter { it.status == ContentStatus.REMOVED_BY_MODERATOR }.map { it.id },
            ),
            notifications.export(sub),
        )
    }
}
