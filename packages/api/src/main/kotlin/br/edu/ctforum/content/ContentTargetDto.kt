package br.edu.ctforum.content

import java.util.UUID

/**
 * What the moderation module may know about a post or a comment (AD-009): who wrote it, its state and, only while it
 * is `ACTIVE`, a short preview of the body as it reads ([Markdown.plainText]): for a post, the title, a line break and
 * the first [PREVIEW_LENGTH] characters; for a comment, the first [PREVIEW_LENGTH] characters. The preview is null for
 * deleted or removed content.
 */
data class ContentTargetDto(
    val id: UUID,
    val authorSub: UUID,
    val status: ContentStatus,
    val preview: String?,
) {
    companion object {
        const val PREVIEW_LENGTH = 200

        /** At most [PREVIEW_LENGTH] characters, without leaving half of a character that takes two (an emoji). */
        fun cut(text: String): String =
            text.take(PREVIEW_LENGTH).let { if (it.lastOrNull()?.isHighSurrogate() == true) it.dropLast(1) else it }
    }
}
