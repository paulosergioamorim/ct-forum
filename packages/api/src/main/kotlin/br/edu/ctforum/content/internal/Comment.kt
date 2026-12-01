package br.edu.ctforum.content.internal

import br.edu.ctforum.content.ContentStatus
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.PostLoad
import jakarta.persistence.PostPersist
import jakarta.persistence.Table
import jakarta.persistence.Transient
import org.hibernate.id.uuid.UuidVersion7Strategy
import org.springframework.data.domain.Persistable
import java.time.Instant
import java.util.UUID

/**
 * A comment of a post. The id is assigned here (UUID v7, the generator behind `@UuidGenerator`) because a root needs
 * `rootId = id` in the same INSERT (plan phase-1 door 3).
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
) : Persistable<UUID> {
    @Id
    @Column(name = "id")
    private val id: UUID = UuidVersion7Strategy.INSTANCE.generateUuid(null)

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

    @Transient
    private var fresh: Boolean = true

    override fun getId(): UUID = id

    override fun isNew(): Boolean = fresh

    @PostPersist
    @PostLoad
    fun markNotNew() {
        fresh = false
    }
}
