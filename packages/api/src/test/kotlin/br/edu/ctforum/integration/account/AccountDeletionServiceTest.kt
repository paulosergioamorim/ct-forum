package br.edu.ctforum.integration.account

import br.edu.ctforum.account.internal.AccountDeletionService
import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.profile.internal.ProfileServiceImpl
import br.edu.ctforum.shared.ApiException
import br.edu.ctforum.support.ContentFixture
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.MovableClock
import br.edu.ctforum.support.TestClockConfig
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.assertRefused
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.Duration
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** `AccountDeletionService`: asking for a deletion, reading it and cancelling it (plan lgpd S2, criteria 7-10). */
@IntegrationTest
@Import(TestJwtConfig::class, TestClockConfig::class)
class AccountDeletionServiceTest {
    @Autowired
    lateinit var deletions: AccountDeletionService

    @Autowired
    lateinit var categories: CategoryServiceImpl

    @Autowired
    lateinit var posts: PostServiceImpl

    @Autowired
    lateinit var profiles: ProfileServiceImpl

    @Autowired
    lateinit var clock: MovableClock

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var txManager: PlatformTransactionManager

    private val content by lazy { ContentFixture(categories, posts, profiles) }

    private fun nickname(sub: UUID) = profiles.findDtos(setOf(sub)).getValue(sub).nickname

    private fun user(): Pair<UUID, String> {
        val sub = content.user()
        return sub to nickname(sub)
    }

    private fun rows(sub: UUID) = jdbc.queryForObject("SELECT count(*) FROM account_deletion WHERE sub = ?", Int::class.java, sub)

    private fun row(sub: UUID) = jdbc.queryForMap("SELECT * FROM account_deletion WHERE sub = ?", sub)

    private fun markErased(sub: UUID) = jdbc.update("UPDATE account_deletion SET erased_at = now() WHERE sub = ?", sub)

    @Test
    fun `criterion 7 - the request is stored for 7 days with a pseudonym of its own, nothing erased yet`() {
        val (sub, nickname) = user()
        val now = clock.instant().truncatedTo(ChronoUnit.MICROS)

        val asked = deletions.request(sub, nickname, eraseContent = false)

        assertEquals(now, asked.requestedAt)
        assertEquals(now.plus(Duration.ofDays(7)), asked.effectiveAt)
        assertEquals(false, asked.eraseContent)
        val stored = row(sub)
        assertNotEquals(sub, stored["pseudonym"])
        assertNull(stored["erased_at"])
        assertNull(stored["identity_deleted_at"])
        assertEquals(false, stored["erase_content"])
    }

    @Test
    fun `criterion 7 - the nickname in other letter case is accepted and eraseContent true is kept`() {
        val (sub, nickname) = user()
        assertEquals(true, deletions.request(sub, nickname.uppercase(), eraseContent = true).eraseContent)
        assertEquals(true, deletions.find(sub).eraseContent)
    }

    @Test
    fun `criterion 7 - two accounts get different pseudonyms`() {
        val (first, firstNickname) = user()
        val (second, secondNickname) = user()
        deletions.request(first, firstNickname, eraseContent = false)
        deletions.request(second, secondNickname, eraseContent = false)
        assertNotEquals(row(first)["pseudonym"], row(second)["pseudonym"])
    }

    @Test
    fun `criterion 8 - another user's nickname is 422 nickname_mismatch and records nothing`() {
        val (sub, _) = user()
        val (other, otherNickname) = user()
        assertRefused(422, "nickname_mismatch") { deletions.request(sub, otherNickname, eraseContent = false) }
        assertEquals(0, rows(sub))
        assertEquals(0, rows(other))
    }

    @Test
    fun `criterion 8 - a second request is 409 deletion_already_requested and leaves the first as it was`() {
        val (sub, nickname) = user()
        deletions.request(sub, nickname, eraseContent = false)
        val first = row(sub)
        clock.advance(Duration.ofDays(1))

        assertRefused(409, "deletion_already_requested") { deletions.request(sub, nickname, eraseContent = true) }

        assertEquals(first, row(sub))
    }

    @Test
    fun `criterion 8 - of two simultaneous requests one is recorded and the other is 409`() {
        val (sub, nickname) = user()
        // The sleep keeps the first row uncommitted while the second request writes, so reading before writing fails.
        jdbc.execute(
            "CREATE OR REPLACE FUNCTION slow_deletion() RETURNS TRIGGER AS \$\$ BEGIN PERFORM pg_sleep(0.3); RETURN NEW; END \$\$ LANGUAGE plpgsql",
        )
        jdbc.execute("CREATE TRIGGER slow_deletion AFTER INSERT ON account_deletion FOR EACH ROW EXECUTE FUNCTION slow_deletion()")
        val pool = Executors.newFixedThreadPool(2)
        try {
            val barrier = CyclicBarrier(2)
            val outcomes =
                List(2) {
                    pool.submit<Result<Unit>> {
                        barrier.await(5, TimeUnit.SECONDS)
                        runCatching<Unit> { deletions.request(sub, nickname, eraseContent = false) }
                    }
                }.map { it.get(20, TimeUnit.SECONDS) }

            assertEquals(1, outcomes.count { it.isSuccess }, "outcomes: $outcomes")
            val refused = outcomes.single { it.isFailure }.exceptionOrNull() as ApiException
            assertEquals(409, refused.status.value())
            assertEquals("deletion_already_requested", refused.code)
            assertEquals(1, rows(sub))
        } finally {
            pool.shutdown()
            jdbc.execute("DROP TRIGGER slow_deletion ON account_deletion")
        }
    }

    @Test
    fun `criterion 9 - reading answers what asking answered, to the stored precision`() {
        val (sub, nickname) = user()
        clock.advance(Duration.ofNanos(1_234_567))
        val asked = deletions.request(sub, nickname, eraseContent = true)
        assertEquals(asked, deletions.find(sub))
    }

    @Test
    fun `criterion 9 - cancelling removes the caller's request alone, and it can be asked for again`() {
        val (sub, nickname) = user()
        val (other, otherNickname) = user()
        deletions.request(sub, nickname, eraseContent = false)
        deletions.request(other, otherNickname, eraseContent = false)

        deletions.cancel(sub)

        assertEquals(0, rows(sub))
        assertEquals(1, rows(other))
        assertRefused(404, "deletion_not_requested") { deletions.find(sub) }
        deletions.request(sub, nickname, eraseContent = true)
        assertEquals(true, deletions.find(sub).eraseContent)
    }

    @Test
    fun `criterion 9 - with no request, reading and cancelling are 404 deletion_not_requested`() {
        val (sub, _) = user()
        assertRefused(404, "deletion_not_requested") { deletions.find(sub) }
        assertRefused(404, "deletion_not_requested") { deletions.cancel(sub) }
    }

    @Test
    fun `criterion 9 - a request already erased is not cancelled, 409 deletion_in_progress`() {
        val (sub, nickname) = user()
        deletions.request(sub, nickname, eraseContent = false)
        markErased(sub)

        assertRefused(409, "deletion_in_progress") { deletions.cancel(sub) }

        assertEquals(1, rows(sub))
    }

    @Test
    fun `criterion 9 - a cancellation that meets an uncommitted erasure waits for it and is 409`() {
        val (sub, nickname) = user()
        deletions.request(sub, nickname, eraseContent = false)
        val pool = Executors.newFixedThreadPool(2)
        val marked = CountDownLatch(1)
        val commit = CountDownLatch(1)
        try {
            val erasure =
                pool.submit {
                    TransactionTemplate(txManager).executeWithoutResult {
                        markErased(sub)
                        marked.countDown()
                        commit.await(10, TimeUnit.SECONDS)
                    }
                }
            marked.await(5, TimeUnit.SECONDS)
            val cancellation = pool.submit<Unit> { deletions.cancel(sub) }
            assertFailsWith<TimeoutException> { cancellation.get(500, TimeUnit.MILLISECONDS) }
            commit.countDown()
            erasure.get(10, TimeUnit.SECONDS)

            assertRefused(409, "deletion_in_progress") {
                runCatching { cancellation.get(10, TimeUnit.SECONDS) }.onFailure { throw it.cause ?: it }
            }
            assertEquals(1, rows(sub))
        } finally {
            commit.countDown()
            pool.shutdown()
        }
    }
}
