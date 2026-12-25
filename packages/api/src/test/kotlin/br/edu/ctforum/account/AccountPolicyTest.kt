package br.edu.ctforum.account

import br.edu.ctforum.account.internal.AccountPolicy
import br.edu.ctforum.shared.error.ApiException
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The rules of asking for a deletion (plan lgpd criteria 7 and 8). */
class AccountPolicyTest {
    private fun refused(
        given: String,
        current: String?,
    ) {
        val error = assertFailsWith<ApiException> { AccountPolicy.requireOwnNickname(given, current) }
        assertEquals(422, error.status.value())
        assertEquals("nickname_mismatch", error.code)
    }

    @Test
    fun `criterion 7 - a deletion takes effect 7 days after it is asked for`() {
        val requestedAt = Instant.parse("2026-12-28T23:30:00Z")
        assertEquals(Instant.parse("2027-01-04T23:30:00Z"), AccountPolicy.effectiveAt(requestedAt))
    }

    @Test
    fun `criterion 7 - the caller's nickname confirms, in any letter case`() {
        AccountPolicy.requireOwnNickname("ana_lima", "ana_lima")
        AccountPolicy.requireOwnNickname("ANA_Lima", "ana_lima")
        AccountPolicy.requireOwnNickname("ana_lima", "Ana_Lima")
    }

    @Test
    fun `criterion 31 - a request is ready to be dropped 24 hours after the identity was deleted`() {
        assertEquals(Instant.parse("2027-01-01T10:00:00Z"), AccountPolicy.settledBefore(Instant.parse("2027-01-02T10:00:00Z")))
    }

    @Test
    fun `criterion 29 - the console page of a user is that of its realm, in the console of master`() {
        val sub = UUID.fromString("0198c1f0-0000-7000-8000-000000000001")
        assertEquals(
            "http://localhost:8180/admin/master/console/#/forum/users/$sub/settings",
            AccountPolicy.consoleUserUrl("http://localhost:8180/realms/forum", sub),
        )
        // A Keycloak served under a path.
        assertEquals(
            "https://id.uni.edu.br/auth/admin/master/console/#/ct-forum/users/$sub/settings",
            AccountPolicy.consoleUserUrl("https://id.uni.edu.br/auth/realms/ct-forum", sub),
        )
    }

    @Test
    fun `criterion 8 - any other text is 422 nickname_mismatch`() {
        refused("ana_lim", "ana_lima")
        refused("ana_limaa", "ana_lima")
        refused(" ana_lima ", "ana_lima")
        refused("", "ana_lima")
    }

    @Test
    fun `criterion 8 - a caller without a profile matches nothing`() {
        refused("ana_lima", null)
    }
}
