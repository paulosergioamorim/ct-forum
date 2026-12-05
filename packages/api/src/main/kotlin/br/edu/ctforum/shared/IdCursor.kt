package br.edu.ctforum.shared

import java.util.UUID

/** The opaque cursor of a list paged by id alone. */
interface IdCursor {
    /** The cursor that resumes after [id]. */
    fun encode(id: UUID): String

    /** The id inside a cursor made by [encode]; anything else is 400 `invalid_cursor`. */
    fun decode(cursor: String): UUID
}
