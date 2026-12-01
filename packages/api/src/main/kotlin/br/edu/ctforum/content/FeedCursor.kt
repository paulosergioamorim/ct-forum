package br.edu.ctforum.content

import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus
import java.util.Base64
import java.util.UUID

/**
 * Opaque cursor of the feed (plan phase-1 door 6): base64url, no padding, of the id of the last item sent.
 * The `top` sort will extend it to `(score, id)`; a cursor of another shape is `invalid_cursor`.
 */
object FeedCursor {
    private val uuid = Regex("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$")

    fun encode(id: UUID): String = Base64.getUrlEncoder().withoutPadding().encodeToString(id.toString().toByteArray())

    fun decode(cursor: String): UUID {
        val text =
            try {
                String(Base64.getUrlDecoder().decode(cursor))
            } catch (_: IllegalArgumentException) {
                throw invalid()
            }
        if (!uuid.matches(text)) throw invalid()
        return UUID.fromString(text)
    }

    private fun invalid() = ApiException(HttpStatus.BAD_REQUEST, "invalid_cursor", "The cursor is not valid.")
}
