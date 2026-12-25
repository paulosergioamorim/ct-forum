package br.edu.ctforum.content.core

import br.edu.ctforum.shared.markdown.MARKDOWN_PREVIEW_LENGTH
import java.util.UUID

/**
 * What another module may know about a post or a comment (AD-009): who wrote it, its state and, only while it
 * is `ACTIVE`, a short preview of the body as it reads ([Markdown.plainText]): for a post, the title, a line break and
 * the first [PREVIEW_LENGTH] characters; for a comment, the first [PREVIEW_LENGTH] characters. The preview is null for
 * deleted or removed content. [postId] is the post itself for a post and the commented post for a comment, also once removed.
 * [parentCommentId] is the comment a comment answers, null for a post and for a root comment. [postTitle] is the title of
 * a post, also once removed, for whoever tells its author of the removal; null for a comment.
 */
data class ContentTargetDto(
    val id: UUID,
    val postId: UUID,
    val authorSub: UUID,
    val status: ContentStatus,
    val preview: String?,
    val parentCommentId: UUID?,
    val postTitle: String? = null,
) {
    companion object {
        const val PREVIEW_LENGTH = MARKDOWN_PREVIEW_LENGTH
    }
}
