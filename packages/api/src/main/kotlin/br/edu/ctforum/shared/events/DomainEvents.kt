package br.edu.ctforum.shared.events

import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * The one way to publish a [DomainEvent], and the only class that uses the `ApplicationEventPublisher` of Spring (AD-036).
 * The publication commits or rolls back together with the change the event tells about.
 */
@Component
class DomainEvents(
    private val publisher: ApplicationEventPublisher,
) {
    /** Demands an open transaction: outside one it throws `IllegalTransactionStateException`. */
    @Transactional(propagation = Propagation.MANDATORY)
    fun publish(event: DomainEvent) = publisher.publishEvent(event)
}
