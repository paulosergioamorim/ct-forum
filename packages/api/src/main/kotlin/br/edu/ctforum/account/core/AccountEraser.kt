package br.edu.ctforum.account.core

import br.edu.ctforum.account.persistence.AccountDeletionRepository
import br.edu.ctforum.content.core.ContentAccountService
import br.edu.ctforum.email.core.EmailAccountService
import br.edu.ctforum.email.core.EmailOutbox
import br.edu.ctforum.moderation.core.ModerationAccountService
import br.edu.ctforum.notification.core.NotificationAccountService
import br.edu.ctforum.profile.core.ProfileAccountService
import br.edu.ctforum.shared.events.PendingEvents
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

/** Erases an account in every module, all of it or nothing (plan lgpd door 6). */
@Component
class AccountEraser(
    private val deletions: AccountDeletionRepository,
    private val profiles: ProfileAccountService,
    private val content: ContentAccountService,
    private val moderation: ModerationAccountService,
    private val notifications: NotificationAccountService,
    private val emailPreferences: EmailAccountService,
    private val pendingEvents: PendingEvents,
    private val outbox: EmailOutbox,
    @param:Value($$"${forum.web.url}") private val webUrl: String,
) {
    /**
     * Erases the account of [sub] if its request is due at [now]. The request is taken first, so a cancellation either
     * came before and nothing happens, or waits and finds the account erased (plan lgpd criterion 24). The administrators
     * are told by an email stored with the erasure or not at all.
     */
    @Transactional
    fun eraseIfDue(
        sub: UUID,
        now: Instant,
    ) {
        if (deletions.claim(sub, now) == 0) return
        val deletion = deletions.findById(sub).orElseThrow()
        erase(sub, deletion.pseudonym, deletion.eraseContent)
        outbox.storeForAdmins(DeletionEmailPolicy.message(webUrl))
    }

    /**
     * Once the identity of [sub] has been gone since [before] or longer, erases once more under the same pseudonym, for
     * what was being written while the account was first erased, and drops the request: no table holds the `sub` any
     * more (plan lgpd criterion 31). All of it or nothing.
     */
    @Transactional
    fun forgetIfSettled(
        sub: UUID,
        before: Instant,
    ) {
        val deletion = deletions.findById(sub).orElse(null) ?: return
        if (deletions.deleteSettled(sub, before) == 0) return
        erase(sub, deletion.pseudonym, deletion.eraseContent)
    }

    private fun erase(
        sub: UUID,
        pseudonym: UUID,
        eraseContent: Boolean,
    ) {
        profiles.erase(sub, pseudonym)
        content.erase(sub, pseudonym, eraseContent)
        moderation.erase(sub, pseudonym)
        notifications.erase(sub)
        emailPreferences.erase(sub)
        pendingEvents.replaceSub(sub, pseudonym)
    }
}
