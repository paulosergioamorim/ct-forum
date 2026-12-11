package br.edu.ctforum.attachment.internal

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

interface AttachmentRepository : JpaRepository<Attachment, UUID> {
    fun findByIdAndOwnerSub(
        id: UUID,
        ownerSub: UUID,
    ): Attachment?

    /** The upload an owner asked last and has not confirmed. */
    fun findFirstByOwnerSubAndPurposeAndStatusOrderByIdDesc(
        ownerSub: UUID,
        purpose: AttachmentPurpose,
        status: AttachmentStatus,
    ): Attachment?

    fun existsByIdAndStatus(
        id: UUID,
        status: AttachmentStatus,
    ): Boolean

    /** The avatars in use of [owners], one statement. */
    @Query(
        """
        SELECT a FROM Attachment a
        WHERE a.ownerSub IN :owners AND a.purpose = 'AVATAR' AND a.status = 'LINKED'
        """,
    )
    fun findAvatarsInUse(owners: Collection<UUID>): List<Attachment>

    /** Gives up the avatar of [ownerSub] that is in use, if there is one: it leaves with the cleanup. */
    @Modifying
    @Query(
        """
        UPDATE Attachment a SET a.status = 'DISCARDED', a.purgeAt = :now
        WHERE a.ownerSub = :ownerSub AND a.purpose = 'AVATAR' AND a.status = 'LINKED'
        """,
    )
    fun discardAvatarInUse(
        ownerSub: UUID,
        now: Instant,
    ): Int

    /** Makes a confirmed upload the avatar in use; 0 when it was changed meanwhile. */
    @Modifying(clearAutomatically = true)
    @Query(
        """
        UPDATE Attachment a SET a.status = 'LINKED', a.purgeAt = NULL
        WHERE a.id = :id AND a.purpose = 'AVATAR' AND a.status = 'PENDING'
        """,
    )
    fun useAsAvatar(id: UUID): Int

    /** Every file of this owner, oldest first. */
    fun findByOwnerSubOrderById(ownerSub: UUID): List<Attachment>

    /** How many files each post of [postIds] has in one of [statuses]. */
    @Query(
        """
        SELECT a.postId AS postId, count(a) AS total FROM Attachment a
        WHERE a.postId IN :postIds AND a.status IN :statuses
        GROUP BY a.postId
        """,
    )
    fun countByPosts(
        postIds: Collection<UUID>,
        statuses: Collection<AttachmentStatus>,
    ): List<FileCount>

    /** The files a post has in some states, in their order. */
    @Query(
        """
        SELECT a FROM Attachment a
        WHERE a.postId = :postId AND a.status IN :statuses
        ORDER BY a.position
        """,
    )
    fun findOfPost(
        postId: UUID,
        statuses: Collection<AttachmentStatus>,
    ): List<Attachment>

    /**
     * Held until the transaction ends, so the uploads of one owner read the bytes held and add to them one at a time
     * (plan attachments criterion 18).
     */
    @Query(
        value = "SELECT count(*) FROM pg_advisory_xact_lock(hashtextextended('attachment-quota:' || CAST(:ownerSub AS text), 0))",
        nativeQuery = true,
    )
    fun lockOwner(ownerSub: UUID): Long

    /** The declared sizes of every file of this owner that still has a row, whatever its state. */
    @Query(
        """
        SELECT COALESCE(SUM(a.size), 0) FROM Attachment a
        WHERE a.ownerSub = :ownerSub AND a.purpose = 'POST'
        """,
    )
    fun bytesHeldBy(ownerSub: UUID): Long

    /** Gives up a file that was never confirmed; the row stays until the cleanup takes it. */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(
        """
        UPDATE Attachment a SET a.status = 'DISCARDED', a.purgeAt = :purgeAt
        WHERE a.id = :id AND a.status = 'PENDING'
        """,
    )
    fun discardPending(
        id: UUID,
        purgeAt: Instant,
    ): Int

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query(
        """
        UPDATE Attachment a SET a.status = 'READY', a.purgeAt = :purgeAt
        WHERE a.id = :id AND a.purpose = 'POST' AND a.status = 'PENDING'
        """,
    )
    fun markReady(
        id: UUID,
        purgeAt: Instant,
    ): Int

    /**
     * One conditional UPDATE (AD-012): of two posts asking for the same file, the second finds it `LINKED` elsewhere.
     * A file the post already has only takes its new position. Native
     * because the entity never writes `post_id` and `position`; it does not clear the persistence context, which still
     * holds the post being written.
     */
    @Modifying
    @Query(
        """
        UPDATE attachment SET status = 'LINKED', post_id = :postId, position = :position, purge_at = NULL
        WHERE id = :id AND owner_sub = :ownerSub
            AND (status = 'READY' OR (status = 'LINKED' AND post_id = :postId))
        """,
        nativeQuery = true,
    )
    fun link(
        id: UUID,
        ownerSub: UUID,
        postId: UUID,
        position: Int,
    ): Int

    /** Discards every file on the post. */
    @Modifying
    @Query(
        """
        UPDATE Attachment a SET a.status = 'DISCARDED', a.purgeAt = :now
        WHERE a.postId = :postId AND a.status = 'LINKED'
        """,
    )
    fun discardOfPost(
        postId: UUID,
        now: Instant,
    ): Int

    /** Discards the files on the post that are not in [kept], which must not be empty. */
    @Modifying
    @Query(
        """
        UPDATE Attachment a SET a.status = 'DISCARDED', a.purgeAt = :now
        WHERE a.postId = :postId AND a.status = 'LINKED' AND a.id NOT IN :kept
        """,
    )
    fun discardLeftOut(
        postId: UUID,
        kept: Collection<UUID>,
        now: Instant,
    ): Int

    /** Keeps every file on the post until [purgeAt]. */
    @Modifying
    @Query(
        """
        UPDATE Attachment a SET a.status = 'RETAINED', a.purgeAt = :purgeAt
        WHERE a.postId = :postId AND a.status = 'LINKED'
        """,
    )
    fun retainOfPost(
        postId: UUID,
        purgeAt: Instant,
    ): Int

    /** Those of [keys] that some row still names. */
    @Query(
        """
        SELECT a.storageKey FROM Attachment a
        WHERE a.storageKey IN :keys
        """,
    )
    fun knownKeys(keys: Collection<String>): Set<String>

    /** The files the cleanup may delete at [now]: past their end date, and their upload url past its own. */
    @Query(
        """
        SELECT a FROM Attachment a
        WHERE a.purgeAt <= :now AND a.uploadExpiresAt <= :now
        ORDER BY a.purgeAt
        """,
    )
    fun findDue(now: Instant): List<Attachment>

    /**
     * Takes a due file for deletion, committed at once: 1 when it is still due, and from then on nobody can confirm or
     * link it; 0 when a confirmation or a post got there first (AD-012).
     */
    @Transactional
    @Modifying
    @Query(
        """
        UPDATE Attachment a SET a.status = 'DISCARDED'
        WHERE a.id = :id AND a.purgeAt <= :now AND a.uploadExpiresAt <= :now
        """,
    )
    fun claim(
        id: UUID,
        now: Instant,
    ): Int

    /** Discards the files of this owner that are not kept as evidence. */
    @Modifying
    @Query(
        """
        UPDATE Attachment a SET a.status = 'DISCARDED', a.purgeAt = :now
        WHERE a.ownerSub = :ownerSub AND a.status IN ('PENDING', 'READY', 'LINKED')
        """,
    )
    fun discardOfOwner(
        ownerSub: UUID,
        now: Instant,
    ): Int

    /** Native because the entity never writes `owner_sub`. */
    @Modifying(clearAutomatically = true)
    @Query(value = "UPDATE attachment SET owner_sub = :pseudonym WHERE owner_sub = :sub", nativeQuery = true)
    fun reassign(
        sub: UUID,
        pseudonym: UUID,
    ): Int
}

/** A row of [AttachmentRepository.countByPosts]; a post without files has none. */
interface FileCount {
    val postId: UUID
    val total: Long
}
