package br.edu.ctforum.email.client

import br.edu.ctforum.email.core.EmailMessage
import br.edu.ctforum.email.core.EmailOutcome
import br.edu.ctforum.email.core.EmailSender
import br.edu.ctforum.email.core.EmailType
import br.edu.ctforum.email.persistence.EmailPreferenceRepository
import br.edu.ctforum.email.persistence.EmailTypePreferenceRepository
import jakarta.mail.SendFailedException
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.mail.MailSendException
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.mail.javamail.MimeMessageHelper
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class SmtpEmailSender(
    private val preferences: EmailPreferenceRepository,
    private val typePreferences: EmailTypePreferenceRepository,
    private val addresses: KeycloakAddressLookup,
    private val mailSender: JavaMailSender,
    @param:Value($$"${forum.email.from}") private val from: String,
) : EmailSender {
    private val log = LoggerFactory.getLogger(javaClass)

    override fun send(
        sub: UUID,
        type: EmailType,
        message: EmailMessage,
    ): EmailOutcome {
        if (switchedOff(sub, type)) return EmailOutcome.SKIPPED_OPTED_OUT
        val address = addresses.addressOf(sub) ?: return EmailOutcome.SKIPPED_NO_ADDRESS
        mailSender.send(mimeMessage(listOf(address), message))
        return EmailOutcome.SENT
    }

    override fun sendToAdmins(message: EmailMessage) {
        val admins = addresses.addressesOfAdmins()
        check(admins.isNotEmpty()) { "The Keycloak group ${KeycloakAddressLookup.ADMINS_GROUP} has nobody to email." }
        try {
            mailSender.send(mimeMessage(admins, message))
        } catch (e: MailSendException) {
            val reached = addressesReached(e)
            if (reached == 0) throw e
            // How many and not which: an address is never logged (AD-107), and the exception carries them.
            log.error("The SMTP server refused {} of the {} addresses of the administrators", admins.size - reached, admins.size)
        }
    }

    /** With `mail.smtp.sendpartial` the server delivers to the addresses it accepts and the send still throws. */
    private fun addressesReached(failure: MailSendException): Int =
        failure.messageExceptions.filterIsInstance<SendFailedException>().sumOf { it.validSentAddresses.orEmpty().size }

    private fun switchedOff(
        sub: UUID,
        type: EmailType,
    ) = preferences.existsBySubAndEnabledFalse(sub) || typePreferences.existsBySubAndTypeAndEnabledFalse(sub, type.name)

    private fun mimeMessage(
        to: List<String>,
        message: EmailMessage,
    ) = mailSender.createMimeMessage().also {
        MimeMessageHelper(it, true, "UTF-8").apply {
            setFrom(from)
            setTo(to.toTypedArray())
            setSubject(message.subject)
            setText(message.text, message.html)
        }
    }
}
