package br.edu.ctforum.integration.email

import br.edu.ctforum.email.core.EmailOutbox
import br.edu.ctforum.email.core.EmailType
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.transaction.IllegalTransactionStateException
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What is stored in `email_outbox` and when (plan feature-slices S2, door 2 and criterion 10). */
class EmailOutboxTest : EmailOutboxFixture() {
    @Autowired
    lateinit var outbox: EmailOutbox

    @Test
    fun `an email is stored with its recipient, its type, who caused it and its text, due at once`() {
        val recipient = UUID.randomUUID()
        val actor = UUID.randomUUID()
        store(recipient, actor)

        val row = waiting().single()
        assertEquals(listOf(recipient, actor, "REPLY"), listOf(row["recipient_sub"], row["actor_sub"], row["type"]))
        assertEquals(
            listOf(message.subject, message.text, message.html),
            listOf(row["subject"], row["text_body"], row["html_body"]),
        )
        assertEquals(0, row["attempts"])
        assertEquals(row["created_at"], row["next_attempt_at"])
    }

    @Test
    fun `an email for the administrators names no account`() {
        storeForAdmins()

        val row = waiting().single()
        listOf("recipient_sub", "actor_sub", "type").forEach { assertNull(row[it], it) }
    }

    @Test
    fun `a transaction that rolls back stores no email`() {
        transactions.executeWithoutResult { transaction ->
            outbox.store(UUID.randomUUID(), UUID.randomUUID(), EmailType.REPLY, message)
            outbox.storeForAdmins(message)
            emails.flush()
            assertEquals(2, waiting().size)
            transaction.setRollbackOnly()
        }

        assertEquals(emptyList(), waiting())
        // The scheduled job goes by the same clock as this outbox: it would have sent what was left.
        assertEquals(0, sender.sent.size + sender.sentToAdmins.size)
    }

    @Test
    fun `the outbox refuses to work outside a transaction`() {
        val sub = UUID.randomUUID()

        assertFailsWith<IllegalTransactionStateException> { outbox.store(sub, sub, EmailType.REPLY, message) }
        assertFailsWith<IllegalTransactionStateException> { outbox.storeForAdmins(message) }
        assertFailsWith<IllegalTransactionStateException> { outbox.erase(sub) }
    }

    @Test
    fun `the table refuses a recipient without a type and a type without a recipient`() {
        val insert =
            """
            INSERT INTO email_outbox (recipient_sub, type, subject, text_body, html_body, next_attempt_at, created_at)
            VALUES (CAST(? AS uuid), ?, 's', 't', 'h', '2100-01-01', '2100-01-01')
            """
        for ((recipient, type) in listOf(UUID.randomUUID() to null, null to "REPLY")) {
            val refused = assertFailsWith<DataIntegrityViolationException> { jdbc.update(insert, recipient, type) }
            assertTrue("email_outbox_recipient_check" in refused.message.orEmpty())
        }
    }

    @Test
    fun `criterion 10 - erasing deletes what is for the account and what it caused, and nothing else`() {
        val ana = UUID.randomUUID()
        val bia = UUID.randomUUID()
        val caio = UUID.randomUUID()
        store(recipient = ana, actor = bia)
        store(recipient = bia, actor = ana)
        store(recipient = bia, actor = caio)
        store(recipient = caio, actor = null)
        storeForAdmins()

        transactions.executeWithoutResult { outbox.erase(ana) }

        assertEquals(listOf<Any?>(bia to caio, caio to null, null to null), waiting().map { it["recipient_sub"] to it["actor_sub"] })
    }
}
