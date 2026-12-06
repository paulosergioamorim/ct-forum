package br.edu.ctforum.integration.account

import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestClockConfig
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.assertRefused
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Import
import java.sql.Timestamp
import java.time.Duration
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.test.assertEquals

/** `IdentityDeletionService`: what awaits an administrator and confirming it (plan lgpd S5, criteria 29-31). */
@IntegrationTest
@Import(TestJwtConfig::class, TestClockConfig::class)
class IdentityDeletionServiceTest : AccountErasureFixture() {
    private fun row(sub: UUID) = jdbc.queryForMap("SELECT * FROM account_deletion WHERE sub = ?", sub)

    private fun confirmedAt(sub: UUID) =
        jdbc.queryForObject("SELECT identity_deleted_at FROM account_deletion WHERE sub = ?", Timestamp::class.java, sub)?.toInstant()

    private fun erasedAt(sub: UUID) =
        requireNotNull(jdbc.queryForObject("SELECT erased_at FROM account_deletion WHERE sub = ?", Timestamp::class.java, sub)).toInstant()

    @Test
    fun `criterion 29 - the erased and unconfirmed accounts are listed, the longest waiting first, with their console page`() {
        // The database is shared with other suites, and the list is of every account of it.
        jdbc.update("DELETE FROM account_deletion")
        assertEquals(emptyList(), identities.pending().items)
        // Erased in the opposite order of their subs, so the order of the list can only come from the date.
        val waiting = List(3) { user() }.sortedByDescending { it.sub.toString() }
        waiting.forEach { erase(it) }
        val confirmed = user()
        erase(confirmed)
        identities.confirm(confirmed.sub)
        val due = user()
        ask(due)
        comeDue()
        // Asked for and still in its 7 days.
        ask(user())

        val items = identities.pending().items

        assertEquals(waiting.map { it.sub }, items.map { it.sub })
        assertEquals(waiting.map { erasedAt(it.sub) }, items.map { it.erasedAt })
        assertEquals(
            waiting.map { "http://localhost:8180/admin/master/console/#/forum/users/${it.sub}/settings" },
            items.map { it.consoleUrl },
        )
    }

    @Test
    fun `criterion 30 - confirming records the time once, and a repeated confirmation leaves it`() {
        val ana = user()
        val other = user()
        erase(other)
        erase(ana)
        clock.advance(Duration.ofNanos(1_234_567))
        val now = clock.instant().truncatedTo(ChronoUnit.MICROS)

        identities.confirm(ana.sub)

        assertEquals(now, confirmedAt(ana.sub))
        assertEquals(null, confirmedAt(other.sub))
        clock.advance(Duration.ofHours(3))
        identities.confirm(ana.sub)
        assertEquals(now, confirmedAt(ana.sub))
    }

    @Test
    fun `criterion 30 - a sub without a request is 404 deletion_not_requested`() {
        assertRefused(404, "deletion_not_requested") { identities.confirm(user().sub) }
        assertRefused(404, "deletion_not_requested") { identities.confirm(UUID.randomUUID()) }
    }

    @Test
    fun `criterion 30 - an account not yet erased is 409 deletion_not_erased and nothing changes, due or not`() {
        val ana = user()
        ask(ana)
        val asked = row(ana.sub)
        assertRefused(409, "deletion_not_erased") { identities.confirm(ana.sub) }
        assertEquals(asked, row(ana.sub))

        comeDue()

        assertRefused(409, "deletion_not_erased") { identities.confirm(ana.sub) }
        assertEquals(asked, row(ana.sub))
    }

    @Test
    fun `criterion 31 - the 24 hours count from the confirmation, and the dropped request is then unknown`() {
        val ana = user()
        erase(ana)
        clock.advance(Duration.ofDays(30))
        identities.confirm(ana.sub)

        clock.advance(Duration.ofHours(24).minusSeconds(1))
        job.run()
        identities.confirm(ana.sub)
        clock.advance(Duration.ofSeconds(1))
        job.run()

        assertRefused(404, "deletion_not_requested") { identities.confirm(ana.sub) }
        assertEquals(emptySet(), placesNaming(ana.sub))
    }
}
