package br.edu.ctforum.attachment.internal

import org.springframework.http.ContentDisposition

/** The accepted formats and how their first bytes read; the declared type is only believed once the file shows it. */
enum class AttachmentType(
    val contentType: String,
    private vararg val signatures: Signature,
) {
    JPEG("image/jpeg", Signature(0, 0xFF, 0xD8, 0xFF)),
    PNG("image/png", Signature(0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)),
    WEBP("image/webp", Signature(0, "RIFF").and(8, "WEBP")),
    GIF("image/gif", Signature(0, "GIF87a"), Signature(0, "GIF89a")),
    PDF("application/pdf", Signature(0, "%PDF-")),
    MP4("video/mp4", Signature(4, "ftyp")),
    WEBM("video/webm", Signature(0, 0x1A, 0x45, 0xDF, 0xA3)),
    ;

    val isVideo: Boolean get() = contentType.startsWith("video/")

    val isImage: Boolean get() = contentType.startsWith("image/")

    /** The largest file of this type, in bytes: 100 MiB for a video, 10 MiB for the rest. */
    val maxSize: Long get() = if (isVideo) 100 * MIB else 10 * MIB

    /**
     * The `Content-Disposition` a download is sent with. A PDF is saved under its name, never opened: inline it would run
     * in the storage's origin.
     */
    fun disposition(fileName: String): String =
        if (this == PDF) {
            ContentDisposition
                .attachment()
                .filename(fileName, Charsets.UTF_8)
                .build()
                .toString()
        } else {
            "inline"
        }

    /** Whether a file that starts with [head] is of this type; [HEAD_LENGTH] bytes are enough to tell. */
    fun matches(head: ByteArray): Boolean = signatures.any { it.matches(head) }

    companion object {
        const val HEAD_LENGTH = 16
        private const val MIB = 1024L * 1024L

        fun of(contentType: String): AttachmentType? = entries.firstOrNull { it.contentType == contentType }
    }
}

/** Bytes expected at some offsets of a file. */
class Signature private constructor(
    private val parts: List<Pair<Int, ByteArray>>,
) {
    constructor(offset: Int, vararg bytes: Int) : this(listOf(offset to ByteArray(bytes.size) { bytes[it].toByte() }))

    constructor(offset: Int, text: String) : this(listOf(offset to text.toByteArray(Charsets.US_ASCII)))

    fun and(
        offset: Int,
        text: String,
    ) = Signature(parts + (offset to text.toByteArray(Charsets.US_ASCII)))

    fun matches(head: ByteArray): Boolean =
        parts.all { (offset, expected) ->
            head.size >= offset + expected.size && head.copyOfRange(offset, offset + expected.size).contentEquals(expected)
        }
}
