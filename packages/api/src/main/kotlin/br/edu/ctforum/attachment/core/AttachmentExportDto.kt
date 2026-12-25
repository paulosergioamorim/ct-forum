package br.edu.ctforum.attachment.core

import java.time.Instant
import java.util.UUID

/** [url] downloads the file until [urlExpiresAt]; both are `null` for a file that is neither on a post, ready nor retained. */
data class AttachmentExportDto(
    val id: UUID,
    val postId: UUID?,
    val fileName: String,
    val contentType: String,
    val size: Long,
    val altText: String?,
    val status: String,
    val createdAt: Instant,
    val url: String?,
    val urlExpiresAt: Instant?,
)
