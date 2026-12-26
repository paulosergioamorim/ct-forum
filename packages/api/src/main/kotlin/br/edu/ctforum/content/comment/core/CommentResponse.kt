package br.edu.ctforum.content.comment.core

import br.edu.ctforum.content.core.AuthorResponse
import br.edu.ctforum.content.core.ContentStatus
import com.fasterxml.jackson.annotation.JsonInclude
import java.time.Instant
import java.util.UUID

/**
 * A comment; `body` and `author` are null unless `status` is `ACTIVE`. `replies` (the whole subtree, oldest first)
 * is present only in the listing.
 */
data class CommentResponse(
    val id: UUID,
    val postId: UUID,
    val parentId: UUID?,
    val depth: Int,
    val body: String?,
    val author: AuthorResponse?,
    val score: Int,
    val myVote: Int,
    val status: ContentStatus,
    val createdAt: Instant,
    val editedAt: Instant?,
    @field:JsonInclude(JsonInclude.Include.NON_NULL)
    val replies: List<CommentResponse>?,
)
