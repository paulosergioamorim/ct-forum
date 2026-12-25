package br.edu.ctforum.shared.events

/**
 * The one way to publish a [DomainEvent] (AD-036). The publication commits or rolls back together with the change the
 * event tells about.
 */
interface DomainEvents {
    /** Demands an open transaction: outside one it throws `IllegalTransactionStateException`. */
    fun publish(event: DomainEvent)
}
