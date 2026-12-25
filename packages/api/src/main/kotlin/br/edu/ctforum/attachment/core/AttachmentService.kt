package br.edu.ctforum.attachment.core

import br.edu.ctforum.attachment.client.ObjectStorage
import br.edu.ctforum.attachment.persistence.Attachment
import br.edu.ctforum.attachment.persistence.AttachmentPurpose
import br.edu.ctforum.attachment.persistence.AttachmentRepository
import br.edu.ctforum.attachment.persistence.AttachmentStatus
import br.edu.ctforum.shared.error.ApiException
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import software.amazon.awssdk.core.exception.SdkException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@Service
class AttachmentService(
    private val attachments: AttachmentRepository,
    private val storage: ObjectStorage,
    private val clock: Clock,
    private val transactions: TransactionTemplate,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    /** A `PENDING` file and the url its bytes go to. The key is new on every call (spike, consequence 2). */
    @Transactional
    fun requestUpload(
        ownerSub: UUID,
        fileName: String,
        contentType: String,
        size: Long,
        isStaff: Boolean,
    ): UploadResponse {
        val type = AttachmentType.of(contentType) ?: throw refused("attachment_type_not_allowed", "This type of file is not accepted.")
        if (size > type.maxSize) throw refused("attachment_too_large", "A file of this type may have at most ${type.maxSize} bytes.")
        val now = now()
        val attachment =
            attachments.save(
                Attachment(
                    ownerSub = ownerSub,
                    storageKey = KEY_PREFIX + UUID.randomUUID(),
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
     * Marks the file `READY` once the object in storage has the declared size and starts like the declared type; a file
     * that does not is discarded and its object deleted. Not one transaction: no database connection waits for the
     * storage, each change of state is one conditional UPDATE, and a discard stays although the answer is a refusal.
     */
    fun confirm(
        id: UUID,
        ownerSub: UUID,
    ): ConfirmedAttachmentResponse {
        val attachment = find(id, ownerSub)
        // Not confirmed any more: someone else changed it meanwhile, so the answer comes from what is there now.
        if (attachment.status == AttachmentStatus.PENDING && !(verifyUploaded(attachment) && markReady(attachment))) {
            return confirm(id, ownerSub)
        }
        return ConfirmedAttachmentResponse(id, attachment.fileName, attachment.contentType, attachment.size)
    }

    /**
     * Sets what an image shows, while its file is on no post; a file that is not an image keeps none. 404
     * `attachment_not_found` for one that is not the owner's, 422 `attachment_not_usable` once it is on a post.
     */
    @Transactional
    fun describe(
        id: UUID,
        ownerSub: UUID,
        altText: String?,
    ) {
        val attachment = find(id, ownerSub)
        val text = altText.takeIf { attachment.type.isImage }
        if (attachments.describe(id, text) == 0) throw notUsable()
    }

    /** A `PENDING` avatar of its own, with the url its bytes go to. (plan profile criterion 22). */
    @Transactional
    fun requestAvatarUpload(
        ownerSub: UUID,
        contentType: String,
        size: Long,
    ): UploadResponse {
        val type = AttachmentType.of(contentType)?.takeIf { it in AVATAR_TYPES }
        if (type == null) throw refused("attachment_type_not_allowed", "An avatar is a JPEG, PNG or WebP image.")
        if (size > AVATAR_MAX_SIZE) throw refused("attachment_too_large", "An avatar may have at most $AVATAR_MAX_SIZE bytes.")
        val now = now()
        val attachment =
            attachments.save(
                Attachment(
                    ownerSub = ownerSub,
                    storageKey = KEY_PREFIX + UUID.randomUUID(),
                    fileName = AVATAR_FILE_NAME,
                    contentType = contentType,
                    size = size,
                    createdAt = now,
                    uploadExpiresAt = now.plus(URL_LIFETIME),
                    purgeAt = now.plus(UNUSED_LIFETIME),
                    purpose = AttachmentPurpose.AVATAR,
                ),
            )
        val upload = storage.presignPut(attachment.storageKey, contentType, size, URL_LIFETIME)
        return UploadResponse(attachment.getId(), upload.url, upload.headers, attachment.uploadExpiresAt)
    }

    /**
     * Makes the last upload [requestAvatarUpload] started the avatar of [ownerSub], once the object is what was declared,
     * and discards the avatar it replaces. Like [confirm], not one transaction around the storage.
     */
    fun confirmAvatar(ownerSub: UUID): String {
        val pending = pendingAvatar(ownerSub)
        if (!verifyUploaded(pending)) return confirmAvatar(ownerSub)
        if (!useAsAvatar(pending)) return confirmAvatar(ownerSub)
        return storage.presignGet(pending.storageKey, URL_LIFETIME, "inline")
    }

    /** Discards the avatar in use; nothing to do when there is none. */
    @Transactional
    fun removeAvatar(ownerSub: UUID) {
        attachments.lockOwner(ownerSub)
        attachments.discardAvatarInUse(ownerSub, now())
    }

    /**
     * The avatar in use of each of [owners], as a download url valid for 5 minutes; an owner without one is absent from
     * the map. One statement, whatever the number of owners.
     */
    @Transactional(readOnly = true)
    fun avatarUrls(owners: Collection<UUID>): Map<UUID, String> =
        if (owners.isEmpty()) {
            emptyMap()
        } else {
            attachments.findAvatarsInUse(owners).associate { it.ownerSub to storage.presignGet(it.storageKey, URL_LIFETIME, "inline") }
        }

    /** The two changes are one transaction under the owner's lock, so two confirmations leave one avatar in use. */
    private fun useAsAvatar(avatar: Attachment): Boolean =
        transactions.execute {
            attachments.lockOwner(avatar.ownerSub)
            // Read under the lock: a confirmation that ran first already made it the avatar, and the avatar in use is not to be discarded.
            val stillPending = attachments.existsByIdAndStatus(avatar.getId(), AttachmentStatus.PENDING)
            if (stillPending) attachments.discardAvatarInUse(avatar.ownerSub, now())
            stillPending && attachments.useAsAvatar(avatar.getId()) == 1
        } == true

    private fun pendingAvatar(ownerSub: UUID): Attachment =
        attachments.findFirstByOwnerSubAndPurposeAndStatusOrderByIdDesc(ownerSub, AttachmentPurpose.AVATAR, AttachmentStatus.PENDING)
            ?: throw ApiException(HttpStatus.NOT_FOUND, "attachment_not_found", "No upload of an avatar is waiting for confirmation.")

    /**
     * Whether the object in storage has the declared size and starts like the declared type; a file that does not is
     * discarded with a 422. False when the object is gone because someone else discarded it meanwhile.
     */
    private fun verifyUploaded(attachment: Attachment): Boolean {
        val stored =
            storage.sizeOf(attachment.storageKey)
                ?: throw ApiException(HttpStatus.CONFLICT, "attachment_not_uploaded", "The file has not reached the storage.")
        if (stored != attachment.size) discardMismatch(attachment)
        val head = storage.head(attachment.storageKey, AttachmentType.HEAD_LENGTH) ?: return false
        if (!attachment.type.matches(head)) discardMismatch(attachment)
        return true
    }

    /** 0 rows: someone else changed it meanwhile. */
    private fun markReady(attachment: Attachment): Boolean = attachments.markReady(attachment.getId(), now().plus(UNUSED_LIFETIME)) == 1

    /**
     * Puts the files [ids] of [ownerSub] on the post [postId], in the order given. Every id must be a `READY` file of that
     * owner that no post has, and appear once: otherwise 422 `attachment_not_usable`. A post holds at most 5 files and 1
     * video: otherwise 422 `attachment_limit_exceeded`. It joins the caller's transaction, so a refusal undoes the whole
     * change.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun link(
        postId: UUID,
        ownerSub: UUID,
        ids: List<UUID>,
    ) {
        if (ids.toSet().size != ids.size) throw notUsable()
        // Rows are locked in id order, so two posts asking for the same files cannot deadlock.
        ids.withIndex().sortedBy { it.value }.forEach { (position, id) ->
            if (attachments.link(id, ownerSub, postId, position) != 1) throw notUsable()
        }
        // Only the files asked for: in [replace] the ones being left out are still on the post here.
        requireWithinLimits(attachments.findOfPost(postId, ON_POST).filter { it.getId() in ids })
    }

    /**
     * Makes [ids] the whole list of files of the post [postId], in the order given: each must be a file the post already
     * has or one that [link] would take, and appear once, otherwise 422 `attachment_not_usable`. The files left out are
     * discarded; an empty list discards all. It joins the caller's transaction, so a refusal undoes the whole change.
     * The caller holds the row lock of the post, so two changes of one list do not mix.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun replace(
        postId: UUID,
        ownerSub: UUID,
        ids: List<UUID>,
    ) {
        // First on the whole list, so what it refuses is refused before any file is touched.
        link(postId, ownerSub, ids)
        if (ids.isEmpty()) discardOfPost(postId) else attachments.discardLeftOut(postId, ids, now())
    }

    /** The author deleted the post [postId]: its files are discarded. It joins the caller's transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    fun discardOfPost(postId: UUID) {
        attachments.discardOfPost(postId, now())
    }

    /**
     * The account of [ownerSub] is erased: its files are discarded, except those kept as evidence of a removal, which
     * stay until their end date, and all of them become [pseudonym]'s. It joins the caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun erase(
        ownerSub: UUID,
        pseudonym: UUID,
    ) {
        attachments.discardOfOwner(ownerSub, now())
        attachments.reassign(ownerSub, pseudonym)
    }

    /**
     * A moderator removed the post [postId]: its files are kept as evidence until [purgeAt], then deleted. It joins the
     * caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun retain(
        postId: UUID,
        purgeAt: Instant,
    ) {
        attachments.retainOfPost(postId, purgeAt)
    }

    /**
     * The files a moderator may see of the post [postId], those on it and those kept after its removal, in their order,
     * each with a download url valid for 5 minutes. One statement.
     */
    @Transactional(readOnly = true)
    fun evidenceOfPost(postId: UUID): List<AttachmentDto> = attachments.findOfPost(postId, EVIDENCE).map { it.toDto() }

    /** How many files each of [postIds] has on it; a post with none is absent from the map. One statement. */
    @Transactional(readOnly = true)
    fun countsOfPosts(postIds: Collection<UUID>): Map<UUID, Int> =
        if (postIds.isEmpty()) {
            emptyMap()
        } else {
            attachments.countByPosts(postIds, ON_POST).associate { it.postId to it.total.toInt() }
        }

    /** The files on a post, in their order, each with a download url valid for 5 minutes. One statement. */
    @Transactional(readOnly = true)
    fun ofPost(postId: UUID): List<AttachmentDto> = attachments.findOfPost(postId, ON_POST).map { it.toDto() }

    /**
     * Every file of [ownerSub] that still has a row, in any state, oldest first. One that is on a post, ready or retained
     * carries a download url valid for 5 minutes. One statement.
     */
    @Transactional(readOnly = true)
    fun exportOf(ownerSub: UUID): List<AttachmentExportDto> =
        attachments.findByOwnerSubOrderById(ownerSub).map {
            val download = if (it.status in DOWNLOADABLE_BY_OWNER) it.toDto() else null
            AttachmentExportDto(
                it.getId(),
                it.postId,
                it.fileName,
                it.contentType,
                it.size,
                it.altText,
                it.status.name,
                it.createdAt,
                download?.url,
                download?.urlExpiresAt,
            )
        }

    private fun Attachment.toDto() =
        AttachmentDto(
            getId(),
            fileName,
            contentType,
            size,
            altText,
            storage.presignGet(storageKey, URL_LIFETIME, type.disposition(fileName)),
            now().plus(URL_LIFETIME),
        )

    /** The type was checked before the row was written. */
    private val Attachment.type: AttachmentType get() = requireNotNull(AttachmentType.of(contentType))

    /** [files] is everything the post is to hold (criterion 15). The refusal undoes the caller's transaction. */
    private fun requireWithinLimits(files: List<Attachment>) {
        if (files.size > MAX_PER_POST || files.count { it.type.isVideo } > MAX_VIDEOS_PER_POST) {
            throw refused(
                "attachment_limit_exceeded",
                "A post holds at most $MAX_PER_POST attachments and $MAX_VIDEOS_PER_POST video.",
            )
        }
    }

    /**
     * Discards a file that is not what was declared and answers 422. If the storage fails to delete the object, the row,
     * due at once, leaves it to the cleanup.
     */
    private fun discardMismatch(attachment: Attachment): Nothing {
        if (attachments.discardPending(attachment.getId(), now()) == 1) {
            try {
                storage.delete(attachment.storageKey)
            } catch (e: SdkException) {
                log.warn("Could not delete the object of the discarded attachment {}", attachment.getId(), e)
            }
        }
        throw refused("attachment_content_mismatch", "The file is not what was declared.")
    }

    /** The file of this owner; a discarded or retained one is gone for them. */
    private fun find(
        id: UUID,
        ownerSub: UUID,
    ): Attachment =
        attachments.findByIdAndOwnerSub(id, ownerSub)?.takeIf { it.status in OWNED && it.purpose == AttachmentPurpose.POST }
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

/** What an avatar may be: the formats a browser draws, up to 2 MiB. */
private val AVATAR_TYPES = setOf(AttachmentType.JPEG, AttachmentType.PNG, AttachmentType.WEBP)
private const val AVATAR_MAX_SIZE = 2L * 1024 * 1024
private const val AVATAR_FILE_NAME = "avatar"

private const val MAX_PER_POST = 5
private const val MAX_VIDEOS_PER_POST = 1

private val ON_POST = setOf(AttachmentStatus.LINKED)

private val EVIDENCE = setOf(AttachmentStatus.LINKED, AttachmentStatus.RETAINED)

private val DOWNLOADABLE_BY_OWNER = setOf(AttachmentStatus.READY, AttachmentStatus.LINKED, AttachmentStatus.RETAINED)

private val OWNED = setOf(AttachmentStatus.PENDING, AttachmentStatus.READY, AttachmentStatus.LINKED)
