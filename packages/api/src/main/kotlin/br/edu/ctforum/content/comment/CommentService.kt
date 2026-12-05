package br.edu.ctforum.content.comment

import br.edu.ctforum.content.CommentExportDto
import br.edu.ctforum.content.ContentTargetDto
import br.edu.ctforum.content.VoteExportDto
import java.util.UUID

/** What the other units may ask about comments and do to them. */
interface CommentService {
    /**
     * Author, state and preview of many comments with one query; ids that do not exist are absent from the map. The
     * preview is as [ContentTargetDto] describes it.
     */
    fun targets(ids: Collection<UUID>): Map<UUID, ContentTargetDto>

    /** Every comment [authorSub] wrote, in any state and with its text, oldest first. One statement. */
    fun exportOf(authorSub: UUID): List<CommentExportDto>

    /** Every vote [userSub] has on comments, oldest first. One statement. */
    fun votesOf(userSub: UUID): List<VoteExportDto>

    /** Moderator removal: 404 `comment_not_found` when absent, 409 `content_removed` when it was not `ACTIVE`. */
    fun removeByModerator(id: UUID)
}
