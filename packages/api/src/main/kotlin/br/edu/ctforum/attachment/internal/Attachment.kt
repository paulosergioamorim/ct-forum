package br.edu.ctforum.attachment.internal

import br.edu.ctforum.shared.UuidEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** Where a file is in its life (plan attachments, states). */
enum class AttachmentStatus {
    /** Upload asked, not confirmed. */
    PENDING,

    /** Confirmed, on no post yet. */
    READY,

    /** On a post. */
    LINKED,

    /** Its post was removed by a moderator: kept as evidence for a while. */
    RETAINED,

    /** Waiting for the cleanup. */
    DISCARDED,
}

/** What a file is for (plan profile door 3). */
enum class AttachmentPurpose {
    /** A file of a post. */
    POST,

    /** The photo of its owner: no post, in use while `LINKED`. */
    AVATAR,
}

/** Every change after the insert is a conditional UPDATE in [AttachmentRepository], never a write through the entity. */
@Entity
@Table(name = "attachment")
class Attachment(
    /** The uploader's `sub`; the profile lives in another module, so there is no association (AD-008). */
    @Column(name = "owner_sub", nullable = false, updatable = false)
    val ownerSub: UUID,
    @Column(name = "storage_key", nullable = false, updatable = false)
    val storageKey: String,
    @Column(name = "file_name", nullable = false, updatable = false, length = 255)
    val fileName: String,
    @Column(name = "content_type", nullable = false, updatable = false)
    val contentType: String,
    @Column(name = "size", nullable = false, updatable = false)
    val size: Long,
    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant,
    @Column(name = "upload_expires_at", nullable = false, updatable = false)
    val uploadExpiresAt: Instant,
    /** When the cleanup may delete the file; null while it has no end date. */
    @Column(name = "purge_at")
    var purgeAt: Instant?,
    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, updatable = false)
    val purpose: AttachmentPurpose = AttachmentPurpose.POST,
) : UuidEntity() {
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    var status: AttachmentStatus = AttachmentStatus.PENDING

    @Column(name = "post_id", insertable = false, updatable = false)
    var postId: UUID? = null
        protected set

    /** The order of the file among those of its post. */
    @Column(name = "position", insertable = false, updatable = false)
    var position: Short? = null
        protected set
}
