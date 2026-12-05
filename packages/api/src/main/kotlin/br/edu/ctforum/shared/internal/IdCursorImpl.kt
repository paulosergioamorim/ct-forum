package br.edu.ctforum.shared.internal

import br.edu.ctforum.shared.ApiException
import br.edu.ctforum.shared.IdCursor
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import java.util.Base64
import java.util.UUID

/** Base64url without padding of the last id sent (AD-017, AD-020). */
@Component
class IdCursorImpl : IdCursor {
    override fun encode(id: UUID): String = Base64.getUrlEncoder().withoutPadding().encodeToString(id.toString().toByteArray())

    override fun decode(cursor: String): UUID =
        try {
            UUID.fromString(String(Base64.getUrlDecoder().decode(cursor)))
        } catch (_: IllegalArgumentException) {
            throw ApiException(HttpStatus.BAD_REQUEST, "invalid_cursor", "The cursor is not valid.")
        }
}
