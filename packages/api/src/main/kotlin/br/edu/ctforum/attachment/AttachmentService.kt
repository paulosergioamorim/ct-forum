package br.edu.ctforum.attachment

import java.time.Instant
import java.util.UUID

/** What the other units may do with the files of posts. */
interface AttachmentService {
    /**
     * Puts the files [ids] of [ownerSub] on the post [postId], in the order given. Every id must be a `READY` file of that
     * owner that no post has, and appear once: otherwise 422 `attachment_not_usable`. A post holds at most 5 files and 1
     * video: otherwise 422 `attachment_limit_exceeded`. It joins the caller's transaction, so a refusal undoes the whole
     * change.
     */
    fun link(
        postId: UUID,
        ownerSub: UUID,
        ids: List<UUID>,
    )

    /**
     * Makes [ids] the whole list of files of the post [postId], in the order given: each must be a file the post already
     * has or one that [link] would take, and appear once, otherwise 422 `attachment_not_usable`. The files left out are
     * discarded; an empty list discards all. It joins the caller's transaction, so a refusal undoes the whole change.
     * The caller holds the row lock of the post, so two changes of one list do not mix.
     */
    fun replace(
        postId: UUID,
        ownerSub: UUID,
        ids: List<UUID>,
    )

    /** The author deleted the post [postId]: its files are discarded. It joins the caller's transaction. */
    fun discardOfPost(postId: UUID)

    /**
     * A moderator removed the post [postId]: its files are kept as evidence until [purgeAt], then deleted. It joins the
     * caller's transaction.
     */
    fun retain(
        postId: UUID,
        purgeAt: Instant,
    )

    /**
     * The files a moderator may see of the post [postId], those on it and those kept after its removal, in their order,
     * each with a download url valid for 5 minutes. One statement.
     */
    fun evidenceOfPost(postId: UUID): List<AttachmentDto>

    /** The files on a post, in their order, each with a download url valid for 5 minutes. One statement. */
    fun ofPost(postId: UUID): List<AttachmentDto>

    /** How many files each of [postIds] has on it; a post with none is absent from the map. One statement. */
    fun countsOfPosts(postIds: Collection<UUID>): Map<UUID, Int>

    /**
     * Every file of [ownerSub] that still has a row, in any state, oldest first. One that is on a post, ready or retained
     * carries a download url valid for 5 minutes. One statement.
     */
    fun exportOf(ownerSub: UUID): List<AttachmentExportDto>

    /**
     * The account of [ownerSub] is erased: its files are discarded, except those kept as evidence of a removal, which
     * stay until their end date, and all of them become [pseudonym]'s. It joins the caller's transaction.
     */
    fun erase(
        ownerSub: UUID,
        pseudonym: UUID,
    )

    /**
     * The avatar in use of each of [owners], as a download url valid for 5 minutes; an owner without one is absent from
     * the map. One statement, whatever the number of owners.
     */
    fun avatarUrls(owners: Collection<UUID>): Map<UUID, String>
}
