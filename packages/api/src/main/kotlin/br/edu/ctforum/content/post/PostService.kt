package br.edu.ctforum.content.post

import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.content.ContentTargetDto
import br.edu.ctforum.content.PostExportDto
import br.edu.ctforum.content.VoteExportDto
import java.util.UUID

/** What the other units may ask about posts and do to them. */
interface PostService {
    /** Whether there is a post with this [id], in any state. */
    fun exists(id: UUID): Boolean

    /** The category of a post, whatever its state. 404 `post_not_found` when absent. */
    fun categoryIdOf(id: UUID): UUID

    /** The author of a post, whatever its state. 404 `post_not_found` when absent. */
    fun authorOf(id: UUID): UUID

    /** The state of a post. 404 `post_not_found` when absent. */
    fun statusOf(id: UUID): ContentStatus

    /**
     * Author, state and preview of many posts with one query; ids that do not exist are absent from the map. The preview
     * is as [ContentTargetDto] describes it.
     */
    fun targets(ids: Collection<UUID>): Map<UUID, ContentTargetDto>

    /** Every post [authorSub] wrote, in any state and with its text, oldest first. One statement. */
    fun exportOf(authorSub: UUID): List<PostExportDto>

    /** Every vote [userSub] has on posts, oldest first. One statement. */
    fun votesOf(userSub: UUID): List<VoteExportDto>

    /** Moderator removal: 404 `post_not_found` when absent, 409 `content_removed` when it was not `ACTIVE`. */
    fun removeByModerator(id: UUID)
}
