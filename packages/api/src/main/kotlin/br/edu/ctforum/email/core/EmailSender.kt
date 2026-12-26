package br.edu.ctforum.email.core

import java.util.UUID

/** Sends an email now. Only [EmailOutboxJob] calls it: another slice stores its email in [EmailOutbox] (AD-112). */
interface EmailSender {
    /**
     * Emails the account [sub] with [message], looking its address up in Keycloak at that moment. Answers
     * [EmailOutcome.SKIPPED_OPTED_OUT] when the account switched off all emails or this [type], and
     * [EmailOutcome.SKIPPED_NO_ADDRESS] when Keycloak has no user or no address for it; both are final, so a caller must
     * not retry them. An unreachable or refusing SMTP server or Keycloak throws, so the email stays in the outbox and
     * is sent again.
     */
    fun send(
        sub: UUID,
        type: EmailType,
        message: EmailMessage,
    ): EmailOutcome

    /**
     * Emails [message] to the administrators, the enabled members of the Keycloak group `admins` (AD-110), in one
     * message where they see each other's address. No switch stops it. An address the SMTP server refuses is logged and
     * does not stop the others. Throws when the group does not exist or has nobody to email, when every address is
     * refused, and when SMTP or Keycloak fails, so the email stays in the outbox and is sent again.
     */
    fun sendToAdmins(message: EmailMessage)
}

/** What a user can switch off. A new value needs a migration that recreates `email_type_preference_type_check`. */
enum class EmailType { REPLY, MENTION, MODERATION }

/** The caller writes the copy, in Portuguese, for both parts. */
data class EmailMessage(
    val subject: String,
    val text: String,
    val html: String,
)

enum class EmailOutcome { SENT, SKIPPED_OPTED_OUT, SKIPPED_NO_ADDRESS }
