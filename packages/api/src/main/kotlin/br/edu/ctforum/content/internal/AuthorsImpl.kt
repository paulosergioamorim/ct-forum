package br.edu.ctforum.content.internal

import br.edu.ctforum.attachment.core.AttachmentService
import br.edu.ctforum.content.AuthorResponse
import br.edu.ctforum.content.Authors
import br.edu.ctforum.profile.core.ProfileService
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional
import java.util.UUID

@Component
class AuthorsImpl(
    private val profiles: ProfileService,
    private val attachments: AttachmentService,
) : Authors {
    @Transactional(readOnly = true)
    override fun of(subs: Set<UUID>): Map<UUID, AuthorResponse> {
        val avatars = attachments.avatarUrls(subs)
        return profiles.findDtos(subs).mapValues { (sub, profile) -> AuthorResponse(sub, profile.nickname, avatars[sub]) }
    }
}
