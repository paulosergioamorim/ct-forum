package br.edu.ctforum.shared.internal

import br.edu.ctforum.shared.DomainEvent
import br.edu.ctforum.shared.DomainEvents
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/** Publishes through the `ApplicationEventPublisher` of Spring, the only class that does (AD-036). */
@Component
class DomainEventsImpl(
    private val publisher: ApplicationEventPublisher,
) : DomainEvents {
    @Transactional(propagation = Propagation.MANDATORY)
    override fun publish(event: DomainEvent) = publisher.publishEvent(event)
}
