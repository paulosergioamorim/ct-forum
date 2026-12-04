package br.edu.ctforum.shared

import org.springframework.http.HttpStatus
import java.util.Base64
import java.util.UUID

/** The opaque cursor of a list paged by id alone: base64url without padding of the last id sent (AD-017, AD-020). */
object IdCursor {
    fun encode(id: UUID): String = Base64.getUrlEncoder().withoutPadding().encodeToString(id.toString().toByteArray())

    /** A cursor that does not decode to a UUID is 400 `invalid_cursor`. */
    fun decode(cursor: String): UUID =
        try {
            UUID.fromString(String(Base64.getUrlDecoder().decode(cursor)))
        } catch (_: IllegalArgumentException) {
            throw ApiException(HttpStatus.BAD_REQUEST, "invalid_cursor", "The cursor is not valid.")
        }
}
