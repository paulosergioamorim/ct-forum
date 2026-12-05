package br.edu.ctforum.content

import java.util.UUID

/** Turns the `@nickname`s of a body into users at the moment it is written, so a later change of nickname does not move the mention. */
interface Mentions {
    /**
     * The users [body] mentions, in the order of the body: nicknames nobody holds and the author are left out, and at
     * most 10 count, not counting [repliedToSub], whom a comment answers. For an edit, give the [previousBody]: only
     * what was added is resolved. One query however many are mentioned, and none for a body without `@`.
     */
    fun resolve(
        body: String,
        authorSub: UUID,
        repliedToSub: UUID? = null,
        previousBody: String? = null,
    ): Set<UUID>
}
