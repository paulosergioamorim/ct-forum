package br.edu.ctforum.notification.persistence

import br.edu.ctforum.notification.core.ModerationKind
import br.edu.ctforum.notification.core.NotificationType
import br.edu.ctforum.notification.core.SourceType
import jakarta.persistence.Column
import jakarta.persistence.DiscriminatorValue
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Inheritance
import jakarta.persistence.InheritanceType
import jakarta.persistence.Table
import org.hibernate.annotations.DiscriminatorFormula
import org.hibernate.annotations.Immutable
import java.time.Instant
import java.util.UUID

/**
 * Read-only: rows are written by native SQL (`NotificationRepository`), with ids from Postgres `uuidv7()`, so that the
 * unique constraint decides concurrent and repeated deliveries. Users and content are ids only (AD-021). One table for
 * every kind (plan email-notifications door 1): `REPLY` and `MENTION` rows are a [ContentNotification], `MODERATION`
 * ones a [ModerationNotification].
 */
@Entity
@Immutable
@Table(name = "notification")
@Inheritance(strategy = InheritanceType.SINGLE_TABLE)
@DiscriminatorFormula("CASE WHEN type = 'MODERATION' THEN 'MODERATION' ELSE 'CONTENT' END")
abstract class Notification(
    @Id
    @Column(name = "id")
    val id: UUID,
    @Column(name = "recipient_sub")
    val recipientSub: UUID,
    @Enumerated(EnumType.STRING)
    @Column(name = "type")
    val type: NotificationType,
    @Enumerated(EnumType.STRING)
    @Column(name = "source_type")
    val sourceType: SourceType,
    @Column(name = "source_id")
    val sourceId: UUID,
    @Column(name = "post_id")
    val postId: UUID?,
    @Column(name = "created_at")
    val createdAt: Instant,
    @Column(name = "read_at")
    val readAt: Instant?,
)

@Entity
@DiscriminatorValue("CONTENT")
class ContentNotification(
    id: UUID,
    recipientSub: UUID,
    type: NotificationType,
    sourceType: SourceType,
    sourceId: UUID,
    postId: UUID,
    createdAt: Instant,
    readAt: Instant?,
    @Column(name = "actor_sub")
    val actorSub: UUID,
) : Notification(id, recipientSub, type, sourceType, sourceId, postId, createdAt, readAt)

@Entity
@DiscriminatorValue("MODERATION")
class ModerationNotification(
    id: UUID,
    recipientSub: UUID,
    type: NotificationType,
    sourceType: SourceType,
    sourceId: UUID,
    postId: UUID?,
    createdAt: Instant,
    readAt: Instant?,
    @Enumerated(EnumType.STRING)
    @Column(name = "moderation_action")
    val moderationAction: ModerationKind,
) : Notification(id, recipientSub, type, sourceType, sourceId, postId, createdAt, readAt)
