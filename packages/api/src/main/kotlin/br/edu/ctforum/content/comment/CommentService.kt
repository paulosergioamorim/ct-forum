package br.edu.ctforum.content.comment

import br.edu.ctforum.content.CommentExportDto
import br.edu.ctforum.content.ContentTargetDto
import br.edu.ctforum.content.VoteExportDto
import org.springframework.modulith.NamedInterface
import java.util.UUID

/** What the other units may ask about comments and do to them. */
@NamedInterface("comment")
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

    /**
     * Erases the text of the comments of deleted accounts, or only of [authorSub]'s, whose evidence period after a
     * moderator removal is over, and answers their ids. It joins the caller's transaction.
     */
    fun eraseExpiredRemovals(authorSub: UUID?): List<UUID>

    /** Moderator removal: 404 `comment_not_found` when absent, 409 `content_removed` when it was not `ACTIVE`. */
    fun removeByModerator(id: UUID)

    /**
     * The account of [sub] is erased: its votes go, leaving every score; the text of the comments it had deleted is
     * erased, and with [eraseContent] its `ACTIVE` comments are deleted and erased too, keeping their place and their
     * replies; all of its comments become [pseudonym]'s. The text of removed comments stays here, until
     * [eraseExpiredRemovals]. What already is [pseudonym]'s is treated the same, so it is safe to run again. It joins the
     * caller's transaction.
     */
    fun erase(
        sub: UUID,
        pseudonym: UUID,
        eraseContent: Boolean,
    )
}
