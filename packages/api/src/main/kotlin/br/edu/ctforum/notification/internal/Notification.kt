package br.edu.ctforum.notification.internal

import br.edu.ctforum.notification.NotificationType
import br.edu.ctforum.notification.SourceType
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.Immutable
import java.time.Instant
import java.util.UUID

/**
 * Read-only: rows are written by native SQL (`NotificationRepository`), with ids from Postgres `uuidv7()`, so that the
 * unique constraint decides concurrent and repeated deliveries. Users and content are ids only (AD-021).
 */
@Entity
@Immutable
@Table(name = "notification")
class Notification(
    @Id
    @Column(name = "id")
    val id: UUID,
    @Column(name = "recipient_sub")
    val recipientSub: UUID,
    @Column(name = "actor_sub")
    val actorSub: UUID,
    @Enumerated(EnumType.STRING)
    @Column(name = "type")
    val type: NotificationType,
    @Enumerated(EnumType.STRING)
    @Column(name = "source_type")
    val sourceType: SourceType,
    @Column(name = "source_id")
    val sourceId: UUID,
    @Column(name = "post_id")
    val postId: UUID,
    @Column(name = "created_at")
    val createdAt: Instant,
    @Column(name = "read_at")
    val readAt: Instant?,
)
