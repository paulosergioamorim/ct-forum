package br.edu.ctforum.account

import br.edu.ctforum.shared.events.DomainEvent
import java.time.Instant

/**
 * An account was erased here and its Keycloak user is still to be deleted by hand (plan deletion-email door 2). It
 * names nobody. It is stored in `event_publication` by class name until consumed, so renaming or moving it, or changing
 * a field, strands the pending publications.
 */
data class AccountErased(
    val erasedAt: Instant,
) : DomainEvent
