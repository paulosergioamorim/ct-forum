package br.edu.ctforum.email.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

interface QueuedEmailRepository : JpaRepository<QueuedEmail, UUID> {
    @Query(
        """
        SELECT e.id FROM QueuedEmail e
        WHERE e.nextAttemptAt <= :now
        ORDER BY e.nextAttemptAt, e.id
        """,
    )
    fun findDue(now: Instant): List<UUID>

    /**
     * Locks a due email until the end of the transaction. Null when another instance has it now, or already sent or
     * postponed it.
     */
    @Query(
        """
        SELECT * FROM email_outbox
        WHERE id = :id AND next_attempt_at <= :now
        FOR UPDATE SKIP LOCKED
        """,
        nativeQuery = true,
    )
    fun take(
        id: UUID,
        now: Instant,
    ): QueuedEmail?

    /** Deletes the emails addressed to [sub] and those it caused. */
    @Modifying
    @Query("DELETE FROM QueuedEmail e WHERE e.recipientSub = :sub OR e.actorSub = :sub")
    fun deleteOfUser(sub: UUID): Int
}
