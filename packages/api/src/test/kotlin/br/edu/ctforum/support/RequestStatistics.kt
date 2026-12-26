package br.edu.ctforum.support

import org.hibernate.engine.spi.SessionFactoryImplementor
import org.hibernate.stat.internal.StatisticsImpl

/**
 * Hibernate's statistics without the statements of the scheduled jobs. They are global to the context, and the email job
 * queries every 5 seconds, so a run of it in the middle of a measurement would add to what the test counts.
 */
class RequestStatistics(
    sessionFactory: SessionFactoryImplementor,
) : StatisticsImpl(sessionFactory) {
    override fun prepareStatement() {
        if (!isScheduledJob()) super.prepareStatement()
    }

    /** The prefix Spring Boot gives to the threads that run `@Scheduled` methods. */
    private fun isScheduledJob() = Thread.currentThread().name.startsWith("scheduling-")
}
