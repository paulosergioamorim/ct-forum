package br.edu.ctforum.shared.events

import java.util.UUID

/** The events published and not yet consumed (AD-035), for what must not keep naming a user. */
interface PendingEvents {
    /** Writes [pseudonym] wherever a stored event names [sub]. It joins the caller's transaction. */
    fun replaceSub(
        sub: UUID,
        pseudonym: UUID,
    )
}
