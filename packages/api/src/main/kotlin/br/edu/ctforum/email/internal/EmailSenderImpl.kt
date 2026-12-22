package br.edu.ctforum.email.internal

import br.edu.ctforum.email.EmailMessage
import br.edu.ctforum.email.EmailOutcome
import br.edu.ctforum.email.EmailSender
import br.edu.ctforum.email.EmailType
import org.springframework.beans.factory.annotation.Value
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.mail.javamail.MimeMessageHelper
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class EmailSenderImpl(
    private val preferences: EmailPreferenceRepository,
    private val typePreferences: EmailTypePreferenceRepository,
    private val addresses: KeycloakAddressLookup,
    private val mailSender: JavaMailSender,
    @param:Value($$"${forum.email.from}") private val from: String,
) : EmailSender {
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
        mailSender.send(mimeMessage(admins, message))
    }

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
