package br.edu.ctforum.content.post.core

import br.edu.ctforum.content.core.AuthorResponse
import br.edu.ctforum.content.core.ContentStatus
import java.time.Instant
import java.util.UUID

/** A file of a post: [url] downloads it from the object storage until [urlExpiresAt]. */
data class PostAttachmentResponse(
    val id: UUID,
    val fileName: String,
    val contentType: String,
    val size: Long,
    /** What the author says the image shows; `null` for a file that is not an image or has no description. */
    val altText: String?,
    val url: String,
    val urlExpiresAt: Instant,
)

/**
 * A post; `title`, `body` and `author` are null and `attachments` is empty unless `status` is `ACTIVE`. [commentCount]
 * is its comments in any state, the ones its tree shows.
 */
data class PostResponse(
    val id: UUID,
    val categoryId: UUID,
    val title: String?,
    val body: String?,
    val author: AuthorResponse?,
    val score: Int,
    val myVote: Int,
    val status: ContentStatus,
    val createdAt: Instant,
    val editedAt: Instant?,
    val attachments: List<PostAttachmentResponse>,
    val commentCount: Int,
)

/**
 * A post in a list: the `Post` without `body` and `attachments`, with how many comments (in any state) and files it
 * has and [preview], the first 200 characters of the body as plain text (empty when it has no body).
 */
data class PostSummary(
    val id: UUID,
    val categoryId: UUID,
    val title: String?,
    val author: AuthorResponse?,
    val score: Int,
    val myVote: Int,
    val status: ContentStatus,
    val createdAt: Instant,
    val editedAt: Instant?,
    val commentCount: Int,
    val attachmentCount: Int,
    val preview: String,
)

/**
 * A search hit; only `ACTIVE` posts are searched. [author] is null only when their account is erased while the search
 * runs, between the posts and their authors being read.
 */
data class SearchResult(
    val id: UUID,
    val title: String,
    val categoryId: UUID,
    val author: AuthorResponse?,
    val score: Int,
    val createdAt: Instant,
)
