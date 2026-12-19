package br.edu.ctforum.integration.email

import br.edu.ctforum.account.internal.ExportService
import br.edu.ctforum.account.internal.IdentityResponse
import br.edu.ctforum.email.internal.EmailPreferenceService
import br.edu.ctforum.integration.account.AccountErasureFixture
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestClockConfig
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.TestUser
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import java.util.UUID
import kotlin.test.assertEquals

/** The switches of an account when it is exported and when it is erased (S2, criteria 9 and 10). */
@IntegrationTest
@Import(TestJwtConfig::class, TestClockConfig::class)
class EmailPreferenceAccountTest : AccountErasureFixture() {
    @Autowired
    lateinit var preferences: EmailPreferenceService

    @Autowired
    lateinit var exports: ExportService

    private fun export(user: TestUser) = exports.export(user.sub, IdentityResponse(null, null, null)).emailPreferences

    private fun rows(sub: UUID) =
        count("SELECT count(*) FROM email_preference WHERE sub = ?", sub) +
            count("SELECT count(*) FROM email_type_preference WHERE sub = ?", sub)

    @Test
    fun `criterion 9 - erasing the account deletes the global switch and every type switch, and no one else's`() {
        val ana = user()
        val bruno = user()
        listOf(ana, bruno).forEach {
            preferences.setGlobal(it.sub, false)
            preferences.setType(it.sub, "REPLY", false)
            preferences.setType(it.sub, "MENTION", true)
        }
        assertEquals(3, rows(ana.sub))

        erase(ana)

        assertEquals(0, rows(ana.sub))
        assertEquals(3, rows(bruno.sub))
    }

    @Test
    fun `criterion 10 - the export has the global value and each type the account stored`() {
        val ana = user()
        preferences.setGlobal(ana.sub, false)
        preferences.setType(ana.sub, "REPLY", false)
        preferences.setType(ana.sub, "MODERATION", true)

        val exported = export(ana)

        assertEquals(false, exported.enabled)
        assertEquals(listOf("MODERATION" to true, "REPLY" to false), exported.types.map { it.type to it.enabled })
    }

    @Test
    fun `criterion 10 - an account that stored nothing exports the global switch on and no types`() {
        val exported = export(user())

        assertEquals(true, exported.enabled)
        assertEquals(emptyList(), exported.types)
    }
}
