package br.edu.ctforum.content.core

import br.edu.ctforum.attachment.core.AttachmentService
import br.edu.ctforum.profile.core.ProfileService
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

/** The authors a page of content shows. */
@Component
class Authors(
    private val profiles: ProfileService,
    private val attachments: AttachmentService,
) {
    /**
     * [AuthorResponse] of each of [subs] that has a profile, with the photo it has in use, in two statements whatever
     * the number of authors. A sub without a profile is absent from the map.
     */
    @Transactional(readOnly = true)
    fun of(subs: Set<UUID>): Map<UUID, AuthorResponse> {
        val avatars = attachments.avatarUrls(subs)
        return profiles.findDtos(subs).mapValues { (sub, profile) -> AuthorResponse(sub, profile.nickname, avatars[sub]) }
    }
}
