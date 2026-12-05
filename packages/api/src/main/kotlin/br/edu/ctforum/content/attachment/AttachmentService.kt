package br.edu.ctforum.content.attachment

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

    /** The files on a post, in their order, each with a download url valid for 5 minutes. One statement. */
    fun ofPost(postId: UUID): List<AttachmentDto>
}
