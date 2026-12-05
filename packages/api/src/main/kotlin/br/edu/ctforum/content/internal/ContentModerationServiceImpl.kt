package br.edu.ctforum.content.internal

import br.edu.ctforum.content.ContentModerationService
import br.edu.ctforum.content.comment.CommentService
import br.edu.ctforum.content.post.PostService
import org.springframework.stereotype.Service
import java.util.UUID

/** Each slice owns its removal (one conditional UPDATE, AD-012), so this only routes (criteria 37 and 46). */
@Service
class ContentModerationServiceImpl(
    private val posts: PostService,
    private val comments: CommentService,
) : ContentModerationService {
    override fun removePost(id: UUID) = posts.removeByModerator(id)

    override fun removeComment(id: UUID) = comments.removeByModerator(id)

    override fun postTargets(ids: Collection<UUID>) = posts.targets(ids)

    override fun commentTargets(ids: Collection<UUID>) = comments.targets(ids)
}
