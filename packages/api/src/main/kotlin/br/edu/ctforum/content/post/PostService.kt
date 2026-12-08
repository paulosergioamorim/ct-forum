package br.edu.ctforum.content.post

import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.content.ContentTargetDto
import br.edu.ctforum.content.PostExportDto
import br.edu.ctforum.content.VoteExportDto
import org.springframework.modulith.NamedInterface
import java.util.UUID

/** What the other units may ask about posts and do to them. */
@NamedInterface("post")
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

    /**
     * Erases the text of the posts of deleted accounts, or only of [authorSub]'s, whose evidence period after a
     * moderator removal is over, and answers their ids. It joins the caller's transaction.
     */
    fun eraseExpiredRemovals(authorSub: UUID?): List<UUID>

    /** Moderator removal: 404 `post_not_found` when absent, 409 `content_removed` when it was not `ACTIVE`. */
    fun removeByModerator(id: UUID)

    /**
     * The account of [sub] is erased: its votes go, leaving every score; the text of the posts it had deleted is erased,
     * and with [eraseContent] its `ACTIVE` posts are deleted and erased too; all of its posts become [pseudonym]'s. The
     * text of removed posts stays here, until [eraseExpiredRemovals]. What already is [pseudonym]'s is treated the same,
     * so it is safe to run again. It joins the caller's transaction.
     */
    fun erase(
        sub: UUID,
        pseudonym: UUID,
        eraseContent: Boolean,
    )
}
