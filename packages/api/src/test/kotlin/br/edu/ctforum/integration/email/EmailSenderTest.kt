package br.edu.ctforum.integration.email

import br.edu.ctforum.email.client.KeycloakAddressLookup
import br.edu.ctforum.email.client.SmtpEmailSender
import br.edu.ctforum.email.core.EmailMessage
import br.edu.ctforum.email.core.EmailOutcome
import br.edu.ctforum.email.core.EmailType
import br.edu.ctforum.email.persistence.EmailPreference
import br.edu.ctforum.email.persistence.EmailPreferenceRepository
import br.edu.ctforum.email.persistence.EmailTypePreference
import br.edu.ctforum.email.persistence.EmailTypePreferenceRepository
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.KeycloakServer
import br.edu.ctforum.support.MailpitServer
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mail.MailException
import org.springframework.mail.javamail.JavaMailSenderImpl
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.ResourceAccessException
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `EmailSender` against a real Keycloak (the dev realm file), a real SMTP server and Postgres (S1, criteria 1-6). */
@IntegrationTest
@ExtendWith(OutputCaptureExtension::class)
class EmailSenderTest {
    @Autowired
    lateinit var sender: SmtpEmailSender

    @Autowired
    lateinit var preferences: EmailPreferenceRepository

    @Autowired
    lateinit var typePreferences: EmailTypePreferenceRepository

    @Autowired
    lateinit var addresses: KeycloakAddressLookup

    @Autowired
    lateinit var jdbc: JdbcTemplate

    companion object {
        private const val PASSWORD = "uma-senha-de-teste"

        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri") { KeycloakServer.issuer }
            registry.add("spring.mail.host") { MailpitServer.smtpHost }
            registry.add("spring.mail.port") { MailpitServer.smtpPort }
            registry.add("forum.email.from") { "no-reply@uni.edu.br" }
        }
    }

    private class Person {
        val username = "p${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val email = "$username@uni.edu.br"
        val sub: UUID = KeycloakServer.createUser(username, email, PASSWORD)
    }

    private val message = EmailMessage("Nova resposta", "Alguém respondeu ao seu post.", "<p>Alguém <b>respondeu</b> ao seu post.</p>")

    private fun send(
        sub: UUID,
        type: EmailType = EmailType.REPLY,
    ) = sender.send(sub, type, message)

    @Test
    fun `an account with an address and no preference rows receives one multipart message`() {
        val person = Person()

        assertEquals(EmailOutcome.SENT, send(person.sub))

        val received = MailpitServer.messagesTo(person.email).single()
        assertEquals("no-reply@uni.edu.br", received["From"]["Address"].asString())
        assertEquals("Nova resposta", received["Subject"].asString())
        assertEquals("Alguém respondeu ao seu post.", received["Text"].asString().trim())
        assertTrue(received["HTML"].asString().contains("<b>respondeu</b>"))
    }

    @Test
    fun `an account that switched off all emails receives none and Keycloak is not asked`() {
        val unknownToKeycloak = UUID.randomUUID()
        preferences.save(EmailPreference(unknownToKeycloak, enabled = false))

        // Keycloak would answer SKIPPED_NO_ADDRESS for this sub: the answer shows it was never asked.
        assertEquals(EmailOutcome.SKIPPED_OPTED_OUT, send(unknownToKeycloak))
        assertEquals(EmailOutcome.SKIPPED_OPTED_OUT, send(unknownToKeycloak, EmailType.MODERATION))
    }

    @Test
    fun `a global switch that is on does not stop a message`() {
        val person = Person()
        preferences.save(EmailPreference(person.sub, enabled = true))

        assertEquals(EmailOutcome.SENT, send(person.sub))
    }

    @Test
    fun `switching off one type stops that type and no other`() {
        val person = Person()
        typePreferences.save(EmailTypePreference(person.sub, EmailType.REPLY.name, enabled = false))

        assertEquals(EmailOutcome.SKIPPED_OPTED_OUT, send(person.sub, EmailType.REPLY))
        assertEquals(EmailOutcome.SENT, send(person.sub, EmailType.MENTION))
        assertEquals(1, MailpitServer.messagesTo(person.email).size)
    }

    @Test
    fun `a type switched on explicitly is sent`() {
        val person = Person()
        typePreferences.save(EmailTypePreference(person.sub, EmailType.REPLY.name, enabled = true))

        assertEquals(EmailOutcome.SENT, send(person.sub, EmailType.REPLY))
    }

    @Test
    fun `a sub Keycloak does not know gets nothing`() {
        assertEquals(EmailOutcome.SKIPPED_NO_ADDRESS, send(UUID.randomUUID()))
    }

    @Test
    fun `a user without an address gets nothing`() {
        val username = "n${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val response = KeycloakServer.admin("POST", "/users", """{"username":"$username","enabled":true}""")
        assertEquals(201, response.statusCode(), response.body())
        val sub =
            UUID.fromString(
                response
                    .headers()
                    .firstValue("Location")
                    .get()
                    .substringAfterLast('/'),
            )

        assertNull(addresses.addressOf(sub))
        assertEquals(EmailOutcome.SKIPPED_NO_ADDRESS, send(sub))
    }

    @Test
    fun `an SMTP server that is down makes send throw`() {
        val person = Person()
        val down =
            JavaMailSenderImpl().apply {
                host = MailpitServer.smtpHost
                port = MailpitServer.closedPort
            }
        val senderWithoutSmtp = SmtpEmailSender(preferences, typePreferences, addresses, down, "no-reply@uni.edu.br")

        assertFailsWith<MailException> { senderWithoutSmtp.send(person.sub, EmailType.REPLY, message) }
    }

    @Test
    fun `a Keycloak that refuses the client makes the lookup throw`() {
        val person = Person()
        val refused = KeycloakAddressLookup(KeycloakServer.issuer, "forum-api-mailer", "not-the-secret")

        assertFailsWith<HttpClientErrorException> { refused.addressOf(person.sub) }
    }

    @Test
    fun `a Keycloak that is down makes the lookup throw`() {
        val down = KeycloakAddressLookup("http://localhost:${MailpitServer.closedPort}/realms/forum", "forum-api-mailer", "any")

        assertFailsWith<ResourceAccessException> { down.addressOf(UUID.randomUUID()) }
    }

    private val adminsGroup by lazy { KeycloakServer.read("/group-by-path/admins")["id"].asString() }

    private fun join(sub: UUID) = assertEquals(204, KeycloakServer.admin("PUT", "/users/$sub/groups/$adminsGroup").statusCode())

    private fun leave(sub: UUID) = assertEquals(204, KeycloakServer.admin("DELETE", "/users/$sub/groups/$adminsGroup").statusCode())

    private fun renameAdminsGroup(name: String) =
        assertEquals(204, KeycloakServer.admin("PUT", "/groups/$adminsGroup", """{"name":"$name"}""").statusCode())

    @Test
    fun `deletion-email criteria 1, 9 and 11 - one message to every enabled admin, whatever they switched off`() {
        val ana = Person()
        val disabled = Person()
        val outsider = Person()
        assertEquals(204, KeycloakServer.admin("PUT", "/users/${disabled.sub}", """{"enabled":false}""").statusCode())
        preferences.save(EmailPreference(ana.sub, enabled = false))
        join(ana.sub)
        join(disabled.sub)
        try {
            sender.sendToAdmins(message)
        } finally {
            leave(ana.sub)
            leave(disabled.sub)
        }

        val received = MailpitServer.messagesTo(ana.email).single()
        assertEquals(setOf("admin@uni.edu.br", ana.email), received["To"].toList().map { it["Address"].asString() }.toSet())
        assertEquals("Nova resposta", received["Subject"].asString())
        assertEquals(emptyList<Any>(), MailpitServer.messagesTo(outsider.email))
    }

    @Test
    fun `deletion-email criterion 1 - more than 100 admins are all read, and one without an address is left out`() {
        val prefix = "many${UUID.randomUUID().toString().take(8)}"
        val withAddress =
            (1..101).map {
                """{"username":"$prefix$it","email":"$prefix$it@uni.edu.br","enabled":true,"groups":["/admins"]}"""
            }
        val withoutAddress = """{"username":"$prefix","enabled":true,"groups":["/admins"]}"""
        val users = (withAddress + withoutAddress).joinToString(",")
        val imported = KeycloakServer.admin("POST", "/partialImport", """{"ifResourceExists":"FAIL","users":[$users]}""")
        assertEquals(200, imported.statusCode(), imported.body())
        try {
            // The 101 and the `admin` of the realm.
            assertEquals(102, addresses.addressesOfAdmins().size)
        } finally {
            KeycloakServer.read("/users?search=$prefix&max=-1").toList().forEach { leave(UUID.fromString(it["id"].asString())) }
        }
    }

    @Test
    fun `an admin whose address the server refuses does not stop the others, and is counted in the log without being named`(
        output: CapturedOutput,
    ) {
        val ana = Person()
        val id = UUID.randomUUID().toString().take(8)
        val refusedAddress = "recusado+$id@uni.edu.br"
        val refused = KeycloakServer.createUser("r$id", refusedAddress, PASSWORD)
        join(ana.sub)
        join(refused)
        try {
            sender.sendToAdmins(message)
        } finally {
            leave(ana.sub)
            leave(refused)
        }

        assertEquals(1, MailpitServer.messagesTo(ana.email).size)
        assertTrue("The SMTP server refused 1 of the 3 addresses of the administrators" in output.all)
        assertFalse(refusedAddress in output.all)
    }

    @Test
    fun `when every address is refused the send throws, for the retry`() {
        val admin =
            UUID.fromString(
                KeycloakServer
                    .read("/users?username=admin&exact=true")
                    .toList()
                    .single()["id"]
                    .asString(),
            )
        val id = UUID.randomUUID().toString().take(8)
        val refused = KeycloakServer.createUser("r$id", "recusado+$id@uni.edu.br", PASSWORD)
        leave(admin)
        join(refused)
        try {
            assertFailsWith<MailException> { sender.sendToAdmins(message) }
        } finally {
            leave(refused)
            join(admin)
        }
    }

    @Test
    fun `deletion-email criterion 8 - without the group or without anyone in it the send throws and names the group`() {
        val admin =
            UUID.fromString(
                KeycloakServer
                    .read("/users?username=admin&exact=true")
                    .toList()
                    .single()["id"]
                    .asString(),
            )
        leave(admin)
        try {
            assertTrue("admins" in assertFailsWith<IllegalStateException> { sender.sendToAdmins(message) }.message.orEmpty())
        } finally {
            join(admin)
        }

        renameAdminsGroup("renamed")
        try {
            assertTrue("admins" in assertFailsWith<IllegalStateException> { sender.sendToAdmins(message) }.message.orEmpty())
        } finally {
            renameAdminsGroup("admins")
        }
    }

    @Test
    fun `every type is accepted by the table and another value is refused`() {
        val sub = UUID.randomUUID()
        EmailType.entries.forEach {
            jdbc.update(
                "INSERT INTO email_type_preference (sub, type, enabled) VALUES (?, ?, false)",
                sub,
                it.name,
            )
        }

        assertFailsWith<org.springframework.dao.DataIntegrityViolationException> {
            jdbc.update("INSERT INTO email_type_preference (sub, type, enabled) VALUES (?, 'OTHER', false)", sub)
        }
    }
}
