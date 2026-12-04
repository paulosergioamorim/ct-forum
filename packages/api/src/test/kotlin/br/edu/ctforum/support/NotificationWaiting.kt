package br.edu.ctforum.support

import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import tools.jackson.databind.json.JsonMapper
import java.time.Duration
import kotlin.test.assertTrue

/** What every notification suite needs: the database, JSON and waiting for the asynchronous listeners. */
abstract class NotificationWaiting {
    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var mapper: JsonMapper

    protected fun publications(): Int = count("SELECT count(*) FROM event_publication")

    protected fun count(
        sql: String,
        vararg args: Any,
    ): Int = requireNotNull(jdbc.queryForObject(sql, Int::class.java, *args))

    protected fun await(
        what: String,
        timeout: Duration = Duration.ofSeconds(10),
        condition: () -> Boolean,
    ) {
        val deadline = System.nanoTime() + timeout.toNanos()
        while (!condition()) {
            assertTrue(System.nanoTime() < deadline, "timed out waiting for $what")
            Thread.sleep(20)
        }
    }

    /** Every publication was consumed (a consumed one is deleted), so "no notification" can be asserted too. */
    protected fun settle() = await("the listeners to finish") { publications() == 0 }
}
