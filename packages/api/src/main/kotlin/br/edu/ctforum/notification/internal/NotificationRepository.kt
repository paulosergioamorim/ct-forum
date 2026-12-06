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

    /** Every notification of this recipient, oldest first. */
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

    /** Every notification a user received or caused. */
    @Modifying
    @Query(value = "DELETE FROM notification WHERE recipient_sub = :sub OR actor_sub = :sub", nativeQuery = true)
    fun deleteOfUser(
        @Param("sub") sub: UUID,
    ): Int
}
