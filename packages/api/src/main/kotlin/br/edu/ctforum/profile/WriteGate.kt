package br.edu.ctforum.profile

import jakarta.servlet.Filter

/** The check that a banned user cannot write (AD-010), as a filter for the security chain. */
interface WriteGate {
    /**
     * A new filter, to be placed after the bearer token is read and before authorization. For a non-GET call on
     * `/api/v1` it ensures the caller has a profile and answers 403 `user_banned` to a banned one, except on asking
     * for and cancelling the deletion of the own account. It is not a bean, so the servlet container does not register
     * it a second time.
     */
    fun filter(): Filter
}
