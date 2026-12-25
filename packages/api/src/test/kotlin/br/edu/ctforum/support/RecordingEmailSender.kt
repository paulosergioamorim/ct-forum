package br.edu.ctforum.support

import br.edu.ctforum.email.core.EmailMessage
import br.edu.ctforum.email.core.EmailOutcome
import br.edu.ctforum.email.core.EmailSender
import br.edu.ctforum.email.core.EmailType
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

data class SentEmail(
    val sub: UUID,
    val type: EmailType,
    val message: EmailMessage,
)

/** Stands in for the real sender, which needs Keycloak and SMTP: keeps every call, and fails when told to. */
class RecordingEmailSender : EmailSender {
    val sent = CopyOnWriteArrayList<SentEmail>()
    val sentToAdmins = CopyOnWriteArrayList<EmailMessage>()

    @Volatile
    var failure: RuntimeException? = null

    @Volatile
    var outcome = EmailOutcome.SENT

    /** Runs before each send with its recipient, null for the administrators: a test blocks or throws here. */
    @Volatile
    var beforeSend: (UUID?) -> Unit = {}

    override fun send(
        sub: UUID,
        type: EmailType,
        message: EmailMessage,
    ): EmailOutcome {
        failure?.let { throw it }
        beforeSend(sub)
        sent += SentEmail(sub, type, message)
        return outcome
    }

    override fun sendToAdmins(message: EmailMessage) {
        failure?.let { throw it }
        beforeSend(null)
        sentToAdmins += message
    }

    fun reset() {
        sent.clear()
        sentToAdmins.clear()
        failure = null
        outcome = EmailOutcome.SENT
        beforeSend = {}
    }
}

@TestConfiguration(proxyBeanMethods = false)
class RecordingEmailConfig {
    @Bean
    @Primary
    fun recordingEmailSender() = RecordingEmailSender()
}
