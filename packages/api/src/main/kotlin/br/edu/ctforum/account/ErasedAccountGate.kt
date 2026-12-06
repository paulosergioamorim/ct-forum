package br.edu.ctforum.account

import jakarta.servlet.Filter

/** The check that a token of a deleted account is refused (plan lgpd door 2), as a filter for the security chain. */
interface ErasedAccountGate {
    /**
     * A new filter, to be placed right after the bearer token is read: it answers 401 `account_deleted` to a token whose
     * account is erased, whatever the route. It is not a bean, so the servlet container does not register it a second
     * time.
     */
    fun filter(): Filter
}
