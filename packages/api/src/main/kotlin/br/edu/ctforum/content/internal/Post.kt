package br.edu.ctforum.content.internal

import br.edu.ctforum.content.ContentStatus
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import org.hibernate.annotations.UuidGenerator
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "post")
class Post(
    @Column(name = "category_id", nullable = false, updatable = false)
    val categoryId: UUID,
    /** The author's `sub`; the profile lives in another module, so there is no association (AD-008). */
    @Column(name = "author_sub", nullable = false, updatable = false)
    val authorSub: UUID,
    @Column(name = "title", nullable = false, length = 150)
    var title: String,
    @Column(name = "body", nullable = false, length = 10000)
    var body: String,
    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant,
) {
    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    @Column(name = "id")
    var id: UUID? = null

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    var status: ContentStatus = ContentStatus.ACTIVE

    /** Changed only by SQL (`score = score + :delta`) from the votes slice on, never through the entity. */
    @Column(name = "score", nullable = false, insertable = false, updatable = false)
    var score: Int = 0

    @Column(name = "edited_at")
    var editedAt: Instant? = null
}
