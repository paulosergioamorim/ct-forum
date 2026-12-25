package br.edu.ctforum.shared.events

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * The events published and not yet consumed (AD-035), for what must not keep naming a user.
 *
 * Rewrites the stored JSON of the registry, where a user is its `sub` as text, so a pending event stays readable
 * (AD-038). The table is the library's, as in [FailedEventResubmission].
 */
@Component
class PendingEvents(
    private val jdbc: JdbcTemplate,
) {
    /** Writes [pseudonym] wherever a stored event names [sub]. It joins the caller's transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    fun replaceSub(
        sub: UUID,
        pseudonym: UUID,
    ) {
        jdbc.update(
            """
            UPDATE event_publication SET serialized_event = replace(serialized_event, ?, ?)
            WHERE strpos(serialized_event, ?) > 0
            """,
            sub.toString(),
            pseudonym.toString(),
            sub.toString(),
        )
    }
}
