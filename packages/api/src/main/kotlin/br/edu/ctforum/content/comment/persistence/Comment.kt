package br.edu.ctforum.content.comment.persistence

import br.edu.ctforum.content.core.ContentStatus
import br.edu.ctforum.shared.entity.UuidEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/**
 * A comment of a post. The id comes from [UuidEntity] and exists before the INSERT, because a root needs
 * `rootId = id` in the same statement (plan phase-1 door 3).
 */
@Entity
@Table(name = "comment")
class Comment(
    @Column(name = "post_id", nullable = false, updatable = false)
    val postId: UUID,
    @Column(name = "parent_id", updatable = false)
    val parentId: UUID?,
    /** The root of the tree; `null` for a root comment, whose root is itself. */
    rootId: UUID?,
    depth: Int,
    /** The author's `sub`; the profile lives in another module, so there is no association (AD-008). */
    @Column(name = "author_sub", nullable = false, updatable = false)
    val authorSub: UUID,
    @Column(name = "body", nullable = false, length = 5000)
    var body: String,
    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant,
) : UuidEntity() {
    @Column(name = "root_id", nullable = false, updatable = false)
    val rootId: UUID = rootId ?: id

    /** 1 to 6, `smallint` in the database (plan phase-1 door 3), so the field is a `Short`. */
    @Column(name = "depth", nullable = false, updatable = false)
    private val depthValue: Short = depth.toShort()

    val depth: Int get() = depthValue.toInt()

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    var status: ContentStatus = ContentStatus.ACTIVE

    /** Changed only by SQL (`score = score + :delta`) from the votes slice on, never through the entity. */
    @Column(name = "score", nullable = false, insertable = false, updatable = false)
    var score: Int = 0

    @Column(name = "edited_at")
    var editedAt: Instant? = null
}
