package br.edu.ctforum.account.internal

import br.edu.ctforum.content.ContentAccountService
import br.edu.ctforum.moderation.ModerationAccountService
import br.edu.ctforum.notification.NotificationAccountService
import br.edu.ctforum.profile.ProfileAccountService
import br.edu.ctforum.shared.PendingEvents
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** Erases an account in every module, all of it or nothing (plan lgpd door 6). */
@Component
class AccountEraser(
    private val profiles: ProfileAccountService,
    private val content: ContentAccountService,
    private val moderation: ModerationAccountService,
    private val notifications: NotificationAccountService,
    private val events: PendingEvents,
) {
    @Transactional
    fun erase(
        sub: UUID,
        pseudonym: UUID,
        eraseContent: Boolean,
    ) {
        profiles.erase(sub, pseudonym)
        content.erase(sub, pseudonym, eraseContent)
        moderation.erase(sub, pseudonym)
        notifications.erase(sub)
        events.replaceSub(sub, pseudonym)
    }
}
