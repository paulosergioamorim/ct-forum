package br.edu.ctforum.content.core

import br.edu.ctforum.attachment.core.AttachmentExportDto
import br.edu.ctforum.attachment.core.AttachmentService
import br.edu.ctforum.content.comment.core.CommentService
import br.edu.ctforum.content.post.core.PostService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.util.UUID

/** What `content` holds of one account: what it exports of it and how it erases it (plan lgpd door 1). */
@Service
class ContentAccountService(
    private val posts: PostService,
    private val comments: CommentService,
    private val attachments: AttachmentService,
) {
    /** Everything [sub] wrote, voted and uploaded, in any state, with a fixed number of statements. */
    @Transactional(readOnly = true)
    fun export(sub: UUID): ContentExportDto =
        ContentExportDto(
            posts.exportOf(sub),
            comments.exportOf(sub),
            (posts.votesOf(sub) + comments.votesOf(sub)).sortedBy { it.createdAt },
            attachments.exportOf(sub),
        )

    /**
     * Gives everything of [sub] to [pseudonym], erases what the account leaves behind and, with [eraseContent], what it
     * had published too. Safe to run again with the same pair. It joins the caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun erase(
        sub: UUID,
        pseudonym: UUID,
        eraseContent: Boolean,
    ) {
        attachments.erase(sub, pseudonym)
        posts.erase(sub, pseudonym, eraseContent)
        comments.erase(sub, pseudonym, eraseContent)
    }

    /**
     * Erases the text of the posts and comments of deleted accounts, or only of the pseudonym [authorSub], that a
     * moderator removed 90 days ago or more (AD-054), and answers which: the reasons of those removals go with the text.
     * Content of accounts that were not deleted is never touched. It joins the caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun eraseExpiredRemovals(authorSub: UUID?): ErasedRemovalsDto =
        ErasedRemovalsDto(posts.eraseExpiredRemovals(authorSub), comments.eraseExpiredRemovals(authorSub))
}

data class ContentExportDto(
    val posts: List<PostExportDto>,
    val comments: List<CommentExportDto>,
    val votes: List<VoteExportDto>,
    val attachments: List<AttachmentExportDto>,
)

/** The posts and comments whose removed text was just erased. */
data class ErasedRemovalsDto(
    val postIds: List<UUID>,
    val commentIds: List<UUID>,
)

data class PostExportDto(
    val id: UUID,
    val categoryId: UUID,
    val title: String,
    val body: String,
    val status: ContentStatus,
    val createdAt: Instant,
    val editedAt: Instant?,
)

data class CommentExportDto(
    val id: UUID,
    val postId: UUID,
    val parentId: UUID?,
    val body: String,
    val status: ContentStatus,
    val createdAt: Instant,
    val editedAt: Instant?,
)

/** [targetType] is `POST` or `COMMENT`. */
data class VoteExportDto(
    val targetType: String,
    val targetId: UUID,
    val value: Int,
    val createdAt: Instant,
)
