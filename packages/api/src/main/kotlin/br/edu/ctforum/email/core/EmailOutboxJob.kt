package br.edu.ctforum.email.core

import br.edu.ctforum.email.persistence.QueuedEmail
import br.edu.ctforum.email.persistence.QueuedEmailRepository
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.support.TransactionTemplate
import java.time.Clock
import java.time.Instant
import java.util.UUID

/**
 * Sends what [EmailOutbox] stored, each email in a transaction of its own that keeps its row locked, so two instances
 * never send the same one. A failure postpones the email and does not hold back the others.
 *
 * An exception is logged by its class only: its message may carry an address, a `sub` or the text (AD-107).
 */
@Component
class EmailOutboxJob(
    private val emails: QueuedEmailRepository,
    private val sender: EmailSender,
    private val transactions: TransactionTemplate,
    private val clock: Clock,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelayString = "PT5S")
    fun run() {
        val now = clock.instant()
        emails.findDue(now).forEach { id -> sendIfStillDue(id, now) }
    }

    private fun sendIfStillDue(
        id: UUID,
        now: Instant,
    ) {
        try {
            transactions.executeWithoutResult { emails.take(id, now)?.let(::process) }
        } catch (e: Exception) {
            // The database failed, so not even the failure is stored: the row is as it was and the next run takes it.
            log.error("Email {} could not be processed and will be tried again: {}", id, e.javaClass.name)
        }
    }

    private fun process(email: QueuedEmail) {
        try {
            send(email)
        } catch (e: Exception) {
            // Not only RuntimeException: JavaMail throws a checked one for an address it cannot read.
            handleFailure(email, e)
            return
        }
        emails.delete(email)
    }

    /** A skipped email is as final as a sent one, so the outcome does not matter. */
    private fun send(email: QueuedEmail) {
        val message = EmailMessage(email.subject, email.textBody, email.htmlBody)
        val recipient = email.recipientSub
        val type = email.type
        if (recipient == null || type == null) {
            sender.sendToAdmins(message)
        } else {
            sender.send(recipient, type, message)
        }
    }

    private fun handleFailure(
        email: QueuedEmail,
        failure: Exception,
    ) {
        email.attempts++
        if (email.attempts >= EmailOutboxPolicy.MAX_FAILURES) {
            emails.delete(email)
            log.error("Email {} of type {} was given up", email.getId(), typeOf(email))
            return
        }
        email.nextAttemptAt = clock.instant() + EmailOutboxPolicy.waitAfter(email.attempts)
        log.warn("Email {} of type {} failed and will be tried again: {}", email.getId(), typeOf(email), failure.javaClass.name)
    }

    private fun typeOf(email: QueuedEmail) = email.type?.name ?: "ADMINS"
}
