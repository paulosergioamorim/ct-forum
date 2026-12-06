package br.edu.ctforum.content

import java.time.Instant
import java.util.UUID

/** What `content` holds of one account: what it exports of it and how it erases it (plan lgpd door 1). */
interface ContentAccountService {
    /** Everything [sub] wrote, voted and uploaded, in any state, with a fixed number of statements. */
    fun export(sub: UUID): ContentExportDto

    /**
     * Gives everything of [sub] to [pseudonym], erases what the account leaves behind and, with [eraseContent], what it
     * had published too. Safe to run again with the same pair. It joins the caller's transaction.
     */
    fun erase(
        sub: UUID,
        pseudonym: UUID,
        eraseContent: Boolean,
    )

    /**
     * Erases the text of the posts and comments of deleted accounts, or only of the pseudonym [authorSub], that a
     * moderator removed 90 days ago or more (AD-054), and answers which: the reasons of those removals go with the text.
     * Content of accounts that were not deleted is never touched. It joins the caller's transaction.
     */
    fun eraseExpiredRemovals(authorSub: UUID?): ErasedRemovalsDto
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

/** [url] downloads the file until [urlExpiresAt]; both are `null` for a file that is neither on a post, ready nor retained. */
data class AttachmentExportDto(
    val id: UUID,
    val postId: UUID?,
    val fileName: String,
    val contentType: String,
    val size: Long,
    val status: String,
    val createdAt: Instant,
    val url: String?,
    val urlExpiresAt: Instant?,
)
