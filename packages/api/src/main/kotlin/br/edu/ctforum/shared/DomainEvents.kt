package br.edu.ctforum.shared

import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * The one way to publish a [DomainEvent] (AD-036). It demands an open transaction, so the publication row of the
 * Spring Modulith registry commits or rolls back together with the change the event tells about. A plain
 * `ApplicationEventPublisher` would accept the call outside a transaction and the listeners would never run.
 */
@Component
class DomainEvents(
    private val publisher: ApplicationEventPublisher,
) {
    @Transactional(propagation = Propagation.MANDATORY)
    fun publish(event: DomainEvent) = publisher.publishEvent(event)
}
