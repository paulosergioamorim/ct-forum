package br.edu.ctforum.content

import br.edu.ctforum.shared.events.DomainEvent
import tools.jackson.databind.annotation.JsonDeserialize
import java.time.Instant
import java.util.UUID

/*
 * What `content` tells other modules (plan notificacao-mencao door 5). Ids only: the text is read from `content` when
 * it is needed, and mentions are already resolved to users, because a nickname may change owner before a listener runs.
 * The events are stored in `event_publication` by class name until consumed, so renaming or moving one, or changing a
 * field, strands the pending publications.
 *
 * `mentionedSubs` is in the order of the body, which the cap of mentions relies on: it is read back as a
 * `LinkedHashSet`, so a publication sent again keeps it.
 */

data class PostPublished(
    val postId: UUID,
    val authorSub: UUID,
    @JsonDeserialize(`as` = LinkedHashSet::class) val mentionedSubs: Set<UUID>,
    val occurredAt: Instant,
) : DomainEvent

/** [mentionedSubs] is who the edit added to the mentions of the body; empty for an edit of the title alone. */
data class PostEdited(
    val postId: UUID,
    val authorSub: UUID,
    @JsonDeserialize(`as` = LinkedHashSet::class) val mentionedSubs: Set<UUID>,
    val occurredAt: Instant,
) : DomainEvent

/** [repliedToSub] is the author of what the comment answers: the parent comment, or the post for a root comment. */
data class CommentPublished(
    val commentId: UUID,
    val postId: UUID,
    val authorSub: UUID,
    val repliedToSub: UUID,
    @JsonDeserialize(`as` = LinkedHashSet::class) val mentionedSubs: Set<UUID>,
    val occurredAt: Instant,
) : DomainEvent

/** [mentionedSubs] is who the edit added to the mentions of the body; [repliedToSub] as in [CommentPublished]. */
data class CommentEdited(
    val commentId: UUID,
    val postId: UUID,
    val authorSub: UUID,
    val repliedToSub: UUID,
    @JsonDeserialize(`as` = LinkedHashSet::class) val mentionedSubs: Set<UUID>,
    val occurredAt: Instant,
) : DomainEvent
