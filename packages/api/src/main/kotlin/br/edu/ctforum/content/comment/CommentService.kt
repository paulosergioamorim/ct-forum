package br.edu.ctforum.content.comment

import br.edu.ctforum.content.ContentTargetDto
import java.util.UUID

/** What the other units may ask about comments and do to them. */
interface CommentService {
    /**
     * Author, state and preview of many comments with one query; ids that do not exist are absent from the map. The
     * preview is as [ContentTargetDto] describes it.
     */
    fun targets(ids: Collection<UUID>): Map<UUID, ContentTargetDto>

    /** Moderator removal: 404 `comment_not_found` when absent, 409 `content_removed` when it was not `ACTIVE`. */
    fun removeByModerator(id: UUID)
}
