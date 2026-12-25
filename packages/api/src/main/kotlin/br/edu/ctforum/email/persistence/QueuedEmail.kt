package br.edu.ctforum.email.persistence

import br.edu.ctforum.email.core.EmailType
import br.edu.ctforum.shared.entity.UuidEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/**
 * An email waiting to be sent (AD-112). Without [recipientSub] and [type] it is for the administrators. [actorSub] is
 * the account the message tells of, so that erasing that account deletes it. [attempts] counts the failures.
 */
@Entity
@Table(name = "email_outbox")
class QueuedEmail(
    @Column(name = "recipient_sub", updatable = false)
    val recipientSub: UUID?,
    @Column(name = "actor_sub", updatable = false)
    val actorSub: UUID?,
    @Enumerated(EnumType.STRING)
    @Column(name = "type", updatable = false)
    val type: EmailType?,
    @Column(name = "subject", nullable = false, updatable = false)
    val subject: String,
    @Column(name = "text_body", nullable = false, updatable = false)
    val textBody: String,
    @Column(name = "html_body", nullable = false, updatable = false)
    val htmlBody: String,
    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant,
    @Column(name = "next_attempt_at", nullable = false)
    var nextAttemptAt: Instant,
    @Column(name = "attempts", nullable = false)
    var attempts: Int = 0,
) : UuidEntity()
