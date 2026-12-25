package br.edu.ctforum.attachment.core

import java.time.Instant
import java.util.UUID

/** Send the bytes with `PUT` to [uploadUrl], with [uploadHeaders], before [expiresAt]; then confirm. */
data class UploadResponse(
    val id: UUID,
    val uploadUrl: String,
    val uploadHeaders: Map<String, String>,
    val expiresAt: Instant,
)

data class ConfirmedAttachmentResponse(
    val id: UUID,
    val fileName: String,
    val contentType: String,
    val size: Long,
)
