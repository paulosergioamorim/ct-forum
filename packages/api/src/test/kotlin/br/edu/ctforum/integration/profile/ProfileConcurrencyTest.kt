package br.edu.ctforum.integration.profile

import br.edu.ctforum.profile.internal.UserProfileRepository
import br.edu.ctforum.support.IntegrationTest
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals

/**
 * Deterministic version of the "two simultaneous first calls" rule (plan criterion 19).
 * Transaction A inserts and stays open; transaction B inserts the same sub and blocks on A's row;
 * when A commits, B must get 0 rows affected - not a primary-key violation.
 */
@IntegrationTest
class ProfileConcurrencyTest {
    @Autowired
    lateinit var repository: UserProfileRepository

    @Autowired
    lateinit var txManager: PlatformTransactionManager

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Test
    fun `second insert for the same sub waits for the first and does nothing instead of failing`() {
        val sub = UUID.randomUUID()
        val tx = TransactionTemplate(txManager)
        val pool = Executors.newFixedThreadPool(2)
        val firstInserted = CountDownLatch(1)
        val secondStarted = CountDownLatch(1)

        val first =
            pool.submit<Int> {
                tx.execute {
                    val rows = repository.insertIfAbsent(sub, "race_nick")
                    firstInserted.countDown()
                    secondStarted.await(5, TimeUnit.SECONDS)
                    Thread.sleep(500) // keep the row uncommitted while the second insert is blocked on it
                    rows
                }!!
            }
        firstInserted.await(5, TimeUnit.SECONDS)
        val second =
            pool.submit<Int> {
                secondStarted.countDown()
                tx.execute { repository.insertIfAbsent(sub, "race_nick_2") }!!
            }

        assertEquals(1, first.get(10, TimeUnit.SECONDS))
        assertEquals(0, second.get(10, TimeUnit.SECONDS))
        pool.shutdown()
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM user_profile WHERE sub = ?", Int::class.java, sub))
    }
}
