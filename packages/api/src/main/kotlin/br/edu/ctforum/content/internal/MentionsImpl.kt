package br.edu.ctforum.content.internal

import br.edu.ctforum.content.Mentions
import br.edu.ctforum.profile.ProfileService
import org.springframework.stereotype.Component
import java.util.UUID

/** Resolving at write time keeps a mention on its user (criterion 23). */
@Component
class MentionsImpl(
    private val profiles: ProfileService,
    private val policy: ContentPolicyImpl,
) : Mentions {
    override fun resolve(
        body: String,
        authorSub: UUID,
        repliedToSub: UUID?,
        previousBody: String?,
    ): Set<UUID> {
        val written = policy.mentionedNicknames(body)
        val nicknames = previousBody?.let { policy.addedNicknames(policy.mentionedNicknames(it), written) } ?: written
        return policy.mentionedUsers(nicknames, profiles.findSubsByNickname(nicknames.toSet()), authorSub, repliedToSub)
    }
}
