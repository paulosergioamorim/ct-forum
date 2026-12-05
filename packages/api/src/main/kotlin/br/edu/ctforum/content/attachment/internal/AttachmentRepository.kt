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
}
