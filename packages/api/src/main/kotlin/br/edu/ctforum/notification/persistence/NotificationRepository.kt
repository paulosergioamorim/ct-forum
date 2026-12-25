package br.edu.ctforum.notification.persistence

import br.edu.ctforum.notification.core.SourceType
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Slice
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
    ): Slice<Notification>

    fun findByRecipientSubAndReadAtIsNullAndIdLessThanOrderByIdDesc(
        recipientSub: UUID,
        before: UUID,
        page: Pageable,
    ): Slice<Notification>

    fun findByRecipientSubOrderById(recipientSub: UUID): List<Notification>

    fun countByRecipientSubAndReadAtIsNull(recipientSub: UUID): Long

    fun existsByIdAndRecipientSub(
        id: UUID,
        recipientSub: UUID,
    ): Boolean

    /** Only an unread one of this recipient changes, so the date of the first reading stays. Returns 0 or 1. */
    @Modifying
    @Query(
        value = "UPDATE notification SET read_at = :now WHERE id = :id AND recipient_sub = :recipient AND read_at IS NULL",
        nativeQuery = true,
    )
    fun markRead(
        @Param("id") id: UUID,
        @Param("recipient") recipientSub: UUID,
        @Param("now") now: Instant,
    ): Int

    @Modifying
    @Query(value = "UPDATE notification SET read_at = :now WHERE recipient_sub = :recipient AND read_at IS NULL", nativeQuery = true)
    fun markAllRead(
        @Param("recipient") recipientSub: UUID,
        @Param("now") now: Instant,
    ): Int

    fun findBySourceTypeAndSourceId(
        sourceType: SourceType,
        sourceId: UUID,
    ): List<Notification>

    /** Held until the transaction ends, so two deliveries about one content count its mentions one after the other. */
    @Query(value = "SELECT count(*) FROM pg_advisory_xact_lock(hashtextextended(CAST(:sourceId AS text), 0))", nativeQuery = true)
    fun lockSource(
        @Param("sourceId") sourceId: UUID,
    ): Long

    /**
     * One notification for each pair of [recipients] and [types] (same position), in one statement, in that order.
     * The unique `(recipient_sub, source_type, source_id)` makes a repeated delivery a no-op (plan door 4). Returns the
     * recipients whose row was new.
     */
    @Query(
        value = """
            INSERT INTO notification (id, recipient_sub, actor_sub, type, source_type, source_id, post_id, created_at)
            SELECT uuidv7(), r.sub, :actor, r.type, :sourceType, :sourceId, :postId, :createdAt
            FROM unnest(CAST(:recipients AS uuid[]), CAST(:types AS text[])) WITH ORDINALITY AS r(sub, type, position)
            ORDER BY r.position
            ON CONFLICT (recipient_sub, source_type, source_id) DO NOTHING
            RETURNING recipient_sub
        """,
        nativeQuery = true,
    )
    fun insertAllIfAbsent(
        @Param("recipients") recipients: Array<UUID>,
        @Param("types") types: Array<String>,
        @Param("actor") actorSub: UUID,
        @Param("sourceType") sourceType: String,
        @Param("sourceId") sourceId: UUID,
        @Param("postId") postId: UUID,
        @Param("createdAt") createdAt: Instant,
    ): List<UUID>

    /** One `MODERATION` notification; a repeated delivery is a no-op. Returns the recipient when the row was new. */
    @Query(
        value = """
            INSERT INTO notification (id, recipient_sub, type, source_type, source_id, post_id, moderation_action, created_at)
            VALUES (uuidv7(), :recipient, 'MODERATION', 'MODERATION_ACTION', :actionId, :postId, :action, :createdAt)
            ON CONFLICT (recipient_sub, source_type, source_id) DO NOTHING
            RETURNING recipient_sub
        """,
        nativeQuery = true,
    )
    fun insertModerationIfAbsent(
        @Param("recipient") recipientSub: UUID,
        @Param("actionId") actionId: UUID,
        @Param("postId") postId: UUID?,
        @Param("action") action: String,
        @Param("createdAt") createdAt: Instant,
    ): List<UUID>

    /** Every notification a user received or caused. */
    @Modifying
    @Query(value = "DELETE FROM notification WHERE recipient_sub = :sub OR actor_sub = :sub", nativeQuery = true)
    fun deleteOfUser(
        @Param("sub") sub: UUID,
    ): Int
}
