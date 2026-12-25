package br.edu.ctforum.moderation

import br.edu.ctforum.shared.events.DomainEvent
import java.time.Instant
import java.util.UUID

/*
 * What `moderation` tells other modules about a decision (plan email-notifications door 3). Ids only: no moderator and
 * no reason ever leave `moderation`. The events are stored in `event_publication` by class name until consumed, so
 * renaming or moving one, or changing a field, strands the pending publications.
 */

data class PostRemovedByModerator(
    val actionId: UUID,
    val postId: UUID,
    val authorSub: UUID,
    val occurredAt: Instant,
) : DomainEvent

data class CommentRemovedByModerator(
    val actionId: UUID,
    val commentId: UUID,
    val postId: UUID,
    val authorSub: UUID,
    val occurredAt: Instant,
) : DomainEvent

data class UserBanned(
    val actionId: UUID,
    val subjectSub: UUID,
    val occurredAt: Instant,
) : DomainEvent

data class UserUnbanned(
    val actionId: UUID,
    val subjectSub: UUID,
    val occurredAt: Instant,
) : DomainEvent
