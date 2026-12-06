package br.edu.ctforum.shared.internal

import br.edu.ctforum.shared.PendingEvents
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/**
 * Rewrites the stored JSON of the registry, where a user is its `sub` as text, so a pending event stays readable
 * (AD-038). The table is the library's, as in [FailedEventResubmission].
 */
@Component
class PendingEventsImpl(
    private val jdbc: JdbcTemplate,
) : PendingEvents {
    @Transactional(propagation = Propagation.MANDATORY)
    override fun replaceSub(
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
