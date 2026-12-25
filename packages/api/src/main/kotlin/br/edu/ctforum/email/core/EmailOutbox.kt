package br.edu.ctforum.email.core

import br.edu.ctforum.email.persistence.QueuedEmail
import br.edu.ctforum.email.persistence.QueuedEmailRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.util.UUID

/**
 * How another slice sends an email (AD-112): the message is stored in the caller's transaction, so it leaves if that
 * commits and never otherwise, and [EmailOutboxJob] sends it.
 */
@Service
class EmailOutbox(
    private val emails: QueuedEmailRepository,
    private val clock: Clock,
) {
    /** Stores [message] for [recipientSub]. [actorSub] is the account it tells of, or null when it tells of none. */
    @Transactional(propagation = Propagation.MANDATORY)
    fun store(
        recipientSub: UUID,
        actorSub: UUID?,
        type: EmailType,
        message: EmailMessage,
    ) = save(recipientSub, actorSub, type, message)

    /** Stores [message] for the administrators. The row names no account, so no erasure deletes it. */
    @Transactional(propagation = Propagation.MANDATORY)
    fun storeForAdmins(message: EmailMessage) = save(null, null, null, message)

    /** Deletes what waits for [sub] and what tells of it to others. */
    @Transactional(propagation = Propagation.MANDATORY)
    fun erase(sub: UUID) {
        emails.deleteOfUser(sub)
    }

    private fun save(
        recipientSub: UUID?,
        actorSub: UUID?,
        type: EmailType?,
        message: EmailMessage,
    ) {
        val now = clock.instant()
        emails.save(
            QueuedEmail(
                recipientSub = recipientSub,
                actorSub = actorSub,
                type = type,
                subject = message.subject,
                textBody = message.text,
                htmlBody = message.html,
                createdAt = now,
                nextAttemptAt = now,
            ),
        )
    }
}
