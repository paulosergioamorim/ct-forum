package br.edu.ctforum.moderation.internal

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.UuidGenerator
import java.time.Instant
import java.util.UUID

enum class ActionType { BAN, UNBAN, REMOVE_POST, REMOVE_COMMENT }

enum class TargetType { USER, POST, COMMENT }

/** Audit row for a moderator decision. The reason lives only here and is never returned by the API (plan door 5). */
@Entity
@Table(name = "moderation_action")
class ModerationAction(
    @Column(name = "actor_sub", nullable = false)
    val actorSub: UUID,
    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false)
    val action: ActionType,
    @Enumerated(EnumType.STRING)
    @Column(name = "target_type", nullable = false)
    val targetType: TargetType,
    @Column(name = "target_id", nullable = false)
    val targetId: UUID,
    @Column(name = "reason")
    val reason: String?,
    @Column(name = "created_at", nullable = false)
    val createdAt: Instant = Instant.now(),
) {
    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    @Column(name = "id")
    var id: UUID? = null
}
