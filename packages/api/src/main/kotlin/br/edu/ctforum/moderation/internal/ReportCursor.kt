package br.edu.ctforum.moderation.internal

import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Base64
import java.util.UUID

/**
 * Opaque cursors of the report queue, base64url without padding (AD-017, AD-020): the OPEN queue carries
 * `count:id` of the last case sent, the RESOLVED list `epochMicros:id`. Any other shape is `invalid_cursor`.
 */
object ReportCursor {
    private const val UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
    private val shape = Regex("^([0-9]{1,18}):($UUID_PATTERN)$")

    /** Before the first page: larger than any count and any id, so the keyset admits every row. */
    val OPEN_START: Pair<Long, UUID> = Long.MAX_VALUE to UUID(-1L, -1L)
    val RESOLVED_START: Pair<Instant, UUID> = Instant.parse("9999-12-31T00:00:00Z") to UUID(-1L, -1L)

    fun encodeOpen(
        count: Long,
        id: UUID,
    ): String = base64("$count:$id")

    fun decodeOpen(cursor: String): Pair<Long, UUID> = decode(cursor).let { it.first to it.second }

    fun encodeResolved(
        at: Instant,
        id: UUID,
    ): String = base64("${ChronoUnit.MICROS.between(Instant.EPOCH, at)}:$id")

    fun decodeResolved(cursor: String): Pair<Instant, UUID> =
        decode(cursor).let { Instant.EPOCH.plus(it.first, ChronoUnit.MICROS) to it.second }

    private fun decode(cursor: String): Pair<Long, UUID> {
        val text =
            try {
                String(Base64.getUrlDecoder().decode(cursor))
            } catch (_: IllegalArgumentException) {
                throw invalid()
            }
        val match = shape.matchEntire(text) ?: throw invalid()
        val number = match.groupValues[1].toLongOrNull() ?: throw invalid()
        return number to UUID.fromString(match.groupValues[2])
    }

    private fun base64(text: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray())

    private fun invalid() = ApiException(HttpStatus.BAD_REQUEST, "invalid_cursor", "The cursor is not valid.")
}
