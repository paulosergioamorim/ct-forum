package br.edu.ctforum.content

import br.edu.ctforum.profile.ProfileService
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * Turns the `@nickname`s of a body into users at the moment it is written, so a later change of nickname does not move
 * the mention (criterion 23). For an edit, give the [previousBody]: only what was added is resolved. One query however many are mentioned, and none for a body without `@`.
 */
@Component
class Mentions(
    private val profiles: ProfileService,
) {
    fun resolve(
        body: String,
        authorSub: UUID,
        repliedToSub: UUID? = null,
        previousBody: String? = null,
    ): Set<UUID> {
        val written = ContentPolicy.mentionedNicknames(body)
        val nicknames = previousBody?.let { ContentPolicy.addedNicknames(ContentPolicy.mentionedNicknames(it), written) } ?: written
        return ContentPolicy.mentionedUsers(nicknames, profiles.findSubsByNickname(nicknames.toSet()), authorSub, repliedToSub)
    }
}
