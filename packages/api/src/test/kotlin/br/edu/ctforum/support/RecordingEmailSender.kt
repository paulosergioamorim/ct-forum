package br.edu.ctforum.support

import br.edu.ctforum.email.EmailMessage
import br.edu.ctforum.email.EmailOutcome
import br.edu.ctforum.email.EmailSender
import br.edu.ctforum.email.EmailType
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

    @Volatile
    var failure: RuntimeException? = null

    @Volatile
    var outcome = EmailOutcome.SENT

    override fun send(
        sub: UUID,
        type: EmailType,
        message: EmailMessage,
    ): EmailOutcome {
        failure?.let { throw it }
        sent += SentEmail(sub, type, message)
        return outcome
    }

    fun reset() {
        sent.clear()
        failure = null
        outcome = EmailOutcome.SENT
    }
}

@TestConfiguration(proxyBeanMethods = false)
class RecordingEmailConfig {
    @Bean
    @Primary
    fun recordingEmailSender() = RecordingEmailSender()
}
