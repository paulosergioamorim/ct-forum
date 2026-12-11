package br.edu.ctforum.content

import java.util.UUID

/** The authors a page of content shows. */
interface Authors {
    /**
     * [AuthorResponse] of each of [subs] that has a profile, with the photo it has in use, in two statements whatever
     * the number of authors. A sub without a profile is absent from the map.
     */
    fun of(subs: Set<UUID>): Map<UUID, AuthorResponse>
}
