package br.edu.ctforum.content.attachment.internal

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

    /** The files a post has in one state, in their order. */
    @Query(
        """
        SELECT a FROM Attachment a
        WHERE a.postId = :postId AND a.status = :status
        ORDER BY a.position
        """,
    )
    fun findOfPost(
        postId: UUID,
        status: AttachmentStatus,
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
        WHERE a.ownerSub = :ownerSub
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
        WHERE a.id = :id AND a.status = 'PENDING'
        """,
    )
    fun markReady(
        id: UUID,
        purgeAt: Instant,
    ): Int

    /**
     * One conditional UPDATE (AD-012): of two posts asking for the same file, the second finds it `LINKED`. Native
     * because the entity never writes `post_id` and `position`; it does not clear the persistence context, which still
     * holds the post being written.
     */
    @Modifying
    @Query(
        """
        UPDATE attachment SET status = 'LINKED', post_id = :postId, position = :position, purge_at = NULL
        WHERE id = :id AND owner_sub = :ownerSub AND status = 'READY'
        """,
        nativeQuery = true,
    )
    fun link(
        id: UUID,
        ownerSub: UUID,
        postId: UUID,
        position: Int,
    ): Int
}
