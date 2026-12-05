package br.edu.ctforum.content.attachment.internal

import br.edu.ctforum.content.attachment.AttachmentDto
import br.edu.ctforum.content.attachment.AttachmentService
import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@Service
class AttachmentServiceImpl(
    private val attachments: AttachmentRepository,
    private val storage: ObjectStorage,
    private val clock: Clock,
) : AttachmentService {
    /** A `PENDING` file and the url its bytes go to. The key is new on every call (spike, consequence 2). */
    @Transactional
    fun requestUpload(
        ownerSub: UUID,
        fileName: String,
        contentType: String,
        size: Long,
        isStaff: Boolean,
    ): UploadResponse {
        if (AttachmentType.of(contentType) == null) {
            throw refused("attachment_type_not_allowed", "This type of file is not accepted.")
        }
        val now = now()
        val attachment =
            attachments.save(
                Attachment(
                    ownerSub = ownerSub,
                    storageKey = "attachments/${UUID.randomUUID()}",
                    fileName = fileName,
                    contentType = contentType,
                    size = size,
                    createdAt = now,
                    uploadExpiresAt = now.plus(URL_LIFETIME),
                    purgeAt = now.plus(UNUSED_LIFETIME),
                ),
            )
        val upload = storage.presignPut(attachment.storageKey, contentType, size, URL_LIFETIME)
        return UploadResponse(attachment.getId(), upload.url, upload.headers, attachment.uploadExpiresAt)
    }

    /**
     * Marks the file `READY` once the object in storage has the declared size and starts like the declared type. Not one
     * transaction: no database connection waits for the storage, and the state changes by one conditional UPDATE.
     */
    fun confirm(
        id: UUID,
        ownerSub: UUID,
    ): ConfirmedAttachmentResponse {
        val attachment = find(id, ownerSub)
        if (attachment.status == AttachmentStatus.PENDING) {
            val stored =
                storage.sizeOf(attachment.storageKey)
                    ?: throw ApiException(HttpStatus.CONFLICT, "attachment_not_uploaded", "The file has not reached the storage.")
            val type = requireNotNull(AttachmentType.of(attachment.contentType))
            if (stored != attachment.size || !type.matches(storage.head(attachment.storageKey, AttachmentType.HEAD_LENGTH))) {
                throw refused("attachment_content_mismatch", "The file is not what was declared.")
            }
            // 0 rows: someone else changed it meanwhile, so the answer comes from what is there now.
            if (attachments.markReady(id, now().plus(UNUSED_LIFETIME)) == 0) return confirm(id, ownerSub)
        }
        return ConfirmedAttachmentResponse(id, attachment.fileName, attachment.contentType, attachment.size)
    }

    @Transactional(propagation = Propagation.MANDATORY)
    override fun link(
        postId: UUID,
        ownerSub: UUID,
        ids: List<UUID>,
    ) {
        if (ids.toSet().size != ids.size) throw notUsable()
        // Rows are locked in id order, so two posts asking for the same files cannot deadlock.
        ids.withIndex().sortedBy { it.value }.forEach { (position, id) ->
            if (attachments.link(id, ownerSub, postId, position) != 1) throw notUsable()
        }
    }

    /**
     * [link] runs first on the whole requested list, so what it refuses is refused before any file is touched; what it
     * does not name is then discarded.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    override fun replace(
        postId: UUID,
        ownerSub: UUID,
        ids: List<UUID>,
    ) {
        link(postId, ownerSub, ids)
        if (ids.isEmpty()) discardOfPost(postId) else attachments.discardLeftOut(postId, ids, now())
    }

    @Transactional(propagation = Propagation.MANDATORY)
    override fun discardOfPost(postId: UUID) {
        attachments.discardOfPost(postId, now())
    }

    @Transactional(propagation = Propagation.MANDATORY)
    override fun retain(postId: UUID) {
        attachments.retainOfPost(postId, now().plus(EVIDENCE_LIFETIME))
    }

    @Transactional(readOnly = true)
    override fun evidenceOfPost(postId: UUID): List<AttachmentDto> = attachments.findOfPost(postId, EVIDENCE).map { it.toDto() }

    @Transactional(readOnly = true)
    override fun ofPost(postId: UUID): List<AttachmentDto> = attachments.findOfPost(postId, ON_POST).map { it.toDto() }

    private fun Attachment.toDto() =
        AttachmentDto(getId(), fileName, contentType, size, storage.presignGet(storageKey, URL_LIFETIME), now().plus(URL_LIFETIME))

    /** The file of this owner; a discarded or retained one is gone for them. */
    private fun find(
        id: UUID,
        ownerSub: UUID,
    ): Attachment =
        attachments.findByIdAndOwnerSub(id, ownerSub)?.takeIf { it.status in OWNED }
            ?: throw ApiException(HttpStatus.NOT_FOUND, "attachment_not_found", "Attachment not found.")

    // Postgres keeps microseconds; truncating keeps the response equal to what is stored.
    private fun now(): Instant = clock.instant().truncatedTo(ChronoUnit.MICROS)

    private fun refused(
        code: String,
        detail: String,
    ) = ApiException(HttpStatus.UNPROCESSABLE_CONTENT, code, detail)

    private fun notUsable() = refused("attachment_not_usable", "An attachment cannot be used: it must be yours, confirmed and unused.")
}

/** How long an upload url and a download url work. */
private val URL_LIFETIME: Duration = Duration.ofMinutes(5)

/** How long a file that is on no post is kept. */
private val UNUSED_LIFETIME: Duration = Duration.ofHours(24)

/** How long the files of a post removed by a moderator are kept. */
private val EVIDENCE_LIFETIME: Duration = Duration.ofDays(90)

private val ON_POST = setOf(AttachmentStatus.LINKED)

private val EVIDENCE = setOf(AttachmentStatus.LINKED, AttachmentStatus.RETAINED)

private val OWNED = setOf(AttachmentStatus.PENDING, AttachmentStatus.READY, AttachmentStatus.LINKED)
