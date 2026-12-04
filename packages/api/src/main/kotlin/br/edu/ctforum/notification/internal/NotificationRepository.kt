package br.edu.ctforum.notification.internal

import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface NotificationRepository : JpaRepository<Notification, UUID> {
    fun findByRecipientSubAndIdLessThanOrderByIdDesc(
        recipientSub: UUID,
        before: UUID,
        page: Pageable,
    ): List<Notification>

    /** The unique `(recipient_sub, source_type, source_id)` makes a repeated delivery a no-op (plan door 4). */
    @Modifying
    @Query(
        value = """
            INSERT INTO notification (id, recipient_sub, actor_sub, type, source_type, source_id, post_id, created_at)
            VALUES (uuidv7(), :recipient, :actor, :type, :sourceType, :sourceId, :postId, :createdAt)
            ON CONFLICT (recipient_sub, source_type, source_id) DO NOTHING
        """,
        nativeQuery = true,
    )
    fun insertIfAbsent(
        @Param("recipient") recipientSub: UUID,
        @Param("actor") actorSub: UUID,
        @Param("type") type: String,
        @Param("sourceType") sourceType: String,
        @Param("sourceId") sourceId: UUID,
        @Param("postId") postId: UUID,
        @Param("createdAt") createdAt: Instant,
    ): Int
}
