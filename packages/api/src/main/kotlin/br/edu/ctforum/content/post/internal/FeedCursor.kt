package br.edu.ctforum.content.post.internal

import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus
import java.util.Base64
import java.util.UUID

/**
 * Opaque cursors of the feed (plan phase-1 door 6), base64url without padding. `new` carries the id of the last item
 * sent; `top` carries `score:id`; `hot` carries `hot:rank:id` (AD-045). A cursor of another shape, or any text that is not one, is `invalid_cursor`.
 */
object FeedCursor {
    private const val UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
    private val newShape = Regex("^$UUID_PATTERN$")
    private val topShape = Regex("^(-?[0-9]{1,10}):($UUID_PATTERN)$")

    private val hotShape = Regex("^hot:(-?[0-9]+(?:\\.[0-9]+)?(?:E-?[0-9]+)?):($UUID_PATTERN)$")

    private val searchShape = Regex("^([0-9]+(?:\\.[0-9]+)?(?:E-?[0-9]+)?):($UUID_PATTERN)$")

    fun encode(id: UUID): String = base64(id.toString())

    fun decode(cursor: String): UUID {
        val text = text(cursor)
        if (!newShape.matches(text)) throw invalid()
        return UUID.fromString(text)
    }

    fun encodeTop(
        score: Int,
        id: UUID,
    ): String = base64("$score:$id")

    fun decodeTop(cursor: String): Pair<Int, UUID> {
        val match = topShape.matchEntire(text(cursor)) ?: throw invalid()
        val score = match.groupValues[1].toIntOrNull() ?: throw invalid()
        return score to UUID.fromString(match.groupValues[2])
    }

    /** `hot` cursor: the `hot_rank` of the last item as the database stores it, then its id. */
    fun encodeHot(
        rank: Double,
        id: UUID,
    ): String = base64("hot:$rank:$id")

    fun decodeHot(cursor: String): Pair<Double, UUID> {
        val match = hotShape.matchEntire(text(cursor)) ?: throw invalid()
        val rank = match.groupValues[1].toDoubleOrNull()?.takeIf { it.isFinite() } ?: throw invalid()
        return rank to UUID.fromString(match.groupValues[2])
    }

    /** Search cursor `rank:id` (phase 2 door 1): the `ts_rank` of the last item as a double, then its id. */
    fun encodeSearch(
        rank: Double,
        id: UUID,
    ): String = base64("$rank:$id")

    fun decodeSearch(cursor: String): Pair<Double, UUID> {
        val match = searchShape.matchEntire(text(cursor)) ?: throw invalid()
        val rank = match.groupValues[1].toDoubleOrNull()?.takeIf { it.isFinite() } ?: throw invalid()
        return rank to UUID.fromString(match.groupValues[2])
    }

    private fun base64(text: String) = Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray())

    private fun text(cursor: String): String =
        try {
            String(Base64.getUrlDecoder().decode(cursor))
        } catch (_: IllegalArgumentException) {
            throw invalid()
        }

    private fun invalid() = ApiException(HttpStatus.BAD_REQUEST, "invalid_cursor", "The cursor is not valid.")
}
