package br.edu.ctforum.email.core

import java.time.Duration

/** Pure rules of what happens to an email that was not sent (AD-014). No I/O. */
object EmailOutboxPolicy {
    /** The failure that gives the email up, about 8.5 hours after the first one. */
    const val MAX_FAILURES = 10

    /** One minute after the first failure, twice as long after each other one. */
    fun waitAfter(failures: Int): Duration = Duration.ofMinutes(1L shl (failures - 1))
}
