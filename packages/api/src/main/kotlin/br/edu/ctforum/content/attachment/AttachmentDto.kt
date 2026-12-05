package br.edu.ctforum.content.attachment

import java.time.Instant
import java.util.UUID

/** A file of a post as a reader gets it: [url] downloads it from the object storage until [urlExpiresAt]. */
data class AttachmentDto(
    val id: UUID,
    val fileName: String,
    val contentType: String,
    val size: Long,
    val url: String,
    val urlExpiresAt: Instant,
)
