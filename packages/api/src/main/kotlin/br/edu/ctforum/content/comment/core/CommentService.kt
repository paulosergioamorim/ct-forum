package br.edu.ctforum.content.comment.core

import br.edu.ctforum.content.category.core.CategoryService
import br.edu.ctforum.content.comment.persistence.Comment
import br.edu.ctforum.content.comment.persistence.CommentRepository
import br.edu.ctforum.content.comment.persistence.CommentVoteRepository
import br.edu.ctforum.content.core.AuthorResponse
import br.edu.ctforum.content.core.Authors
import br.edu.ctforum.content.core.CommentExportDto
import br.edu.ctforum.content.core.ContentPolicy
import br.edu.ctforum.content.core.ContentStatus
import br.edu.ctforum.content.core.ContentTargetDto
import br.edu.ctforum.content.core.Mentions
import br.edu.ctforum.content.core.VoteExportDto
import br.edu.ctforum.content.post.core.PostService
import br.edu.ctforum.notification.core.NotificationPolicy
import br.edu.ctforum.notification.core.NotificationService
import br.edu.ctforum.notification.core.NotificationSource
import br.edu.ctforum.notification.core.Recipient
import br.edu.ctforum.notification.core.ReplyTarget
import br.edu.ctforum.notification.core.SourceType
import br.edu.ctforum.profile.core.ProfileService
import br.edu.ctforum.shared.error.ApiException
import br.edu.ctforum.shared.markdown.Markdown
import br.edu.ctforum.shared.paging.Cursor
import br.edu.ctforum.shared.paging.CursorPage
import br.edu.ctforum.shared.paging.limitOf
import br.edu.ctforum.shared.paging.nextCursor
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@Service
class CommentService(
    private val comments: CommentRepository,
    private val posts: PostService,
    private val categories: CategoryService,
    private val profiles: ProfileService,
    private val authorsOf: Authors,
    private val votes: CommentVoteRepository,
    private val clock: Clock,
    private val cursors: Cursor,
    private val notifications: NotificationService,
    private val mentions: Mentions,
    private val markdown: Markdown,
    private val policy: ContentPolicy,
) {
    @Transactional
    fun create(
        postId: UUID,
        authorSub: UUID,
        body: String,
        parentId: UUID?,
        isStaff: Boolean,
    ): CommentResponse {
        policy.requireActive(posts.statusOf(postId))
        categories.requireCanContribute(posts.categoryIdOf(postId), authorSub, isStaff)
        val parent = parentId?.let { findInPost(it, postId) }
        parent?.let { policy.requireActive(it.status) }
        val depth = policy.childDepth(parent?.depth)
        val accepted = markdown.accept(body).also(policy::requireCommentBody)
        // Postgres keeps microseconds; truncating keeps the response equal to what a later GET returns.
        val comment =
            Comment(postId, parent?.getId(), parent?.rootId, depth, authorSub, accepted, clock.instant().truncatedTo(ChronoUnit.MICROS))
        val saved = comments.saveAndFlush(comment)
        val repliedToSub = repliedTo(postId, parent)
        val mentionedSubs = mentions.resolve(accepted, authorSub, repliedToSub)
        val recipients = NotificationPolicy.recipientsOfComment(authorSub, repliedToSub, mentionedSubs)
        val response = toResponse(saved, authorSub)
        notifyAbout(saved, recipients, response.author, saved.createdAt)
        return response
    }

    /** Roots after [cursor], oldest first, each with its whole subtree; the authors come from one batch lookup. */
    @Transactional(readOnly = true)
    fun list(
        postId: UUID,
        viewerSub: UUID,
        cursor: String?,
        limit: Int?,
    ): CursorPage<CommentResponse> {
        val size = limitOf(limit)
        val after = cursor?.let { cursors.decode(it, CommentCursor.COMMENTS, values = 0).id } ?: START
        if (!posts.exists(postId)) throw ApiException.postNotFound()

        val fetched = comments.findByPostIdAndParentIdIsNullAndIdGreaterThanOrderById(postId, after, PageRequest.ofSize(size))
        val roots = fetched.content
        val descendants =
            if (roots.isEmpty()) emptyList() else comments.findByRootIdInAndParentIdIsNotNullOrderById(roots.map { it.getId() })
        val authors = authorsOf.of((roots + descendants).map { it.authorSub }.toSet())
        val childrenOf = descendants.groupBy { it.parentId }
        val mine = myVotes(viewerSub, roots + descendants)

        fun build(comment: Comment): CommentResponse =
            comment.toResponse(authors, mine[comment.getId()] ?: 0, childrenOf[comment.getId()].orEmpty().map(::build))

        val nextCursor = fetched.nextCursor { cursors.encode(CommentCursor.COMMENTS, it.getId()) }
        return CursorPage(roots.map(::build), nextCursor)
    }

    /** The post of a comment, for the course restriction on votes (404 `comment_not_found` when absent). */
    @Transactional(readOnly = true)
    fun postIdOf(id: UUID): UUID = find(id).postId

    /** Every comment [authorSub] wrote, in any state and with its text, oldest first. One statement. */
    @Transactional(readOnly = true)
    fun exportOf(authorSub: UUID): List<CommentExportDto> =
        comments.findByAuthorSubOrderById(authorSub).map {
            CommentExportDto(it.getId(), it.postId, it.parentId, it.body, it.status, it.createdAt, it.editedAt)
        }

    /** Every vote [userSub] has on comments, oldest first. One statement. */
    @Transactional(readOnly = true)
    fun votesOf(userSub: UUID): List<VoteExportDto> =
        votes.findByUserSubOrderByCreatedAtAscCommentIdAsc(userSub).map {
            VoteExportDto("COMMENT", it.commentId, it.value.toInt(), it.createdAt)
        }

    /**
     * Author, state and preview of many comments with one query; ids that do not exist are absent from the map. The
     * preview is as [ContentTargetDto] describes it.
     */
    @Transactional(readOnly = true)
    fun targets(ids: Collection<UUID>): Map<UUID, ContentTargetDto> =
        if (ids.isEmpty()) {
            emptyMap()
        } else {
            comments.findAllById(ids).associate {
                val preview = if (policy.isVisible(it.status)) previewOf(it) else null
                it.getId() to ContentTargetDto(it.getId(), it.postId, it.authorSub, it.status, preview, it.parentId)
            }
        }

    /**
     * The account of [sub] is erased: its votes go, leaving every score; the text of the comments it had deleted is
     * erased, and with [eraseContent] its `ACTIVE` comments are deleted and erased too, keeping their place and their
     * replies; all of its comments become [pseudonym]'s. The text of removed comments stays here, until
     * [eraseExpiredRemovals]. What already is [pseudonym]'s is treated the same, so it is safe to run again. It joins the
     * caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun erase(
        sub: UUID,
        pseudonym: UUID,
        eraseContent: Boolean,
    ) {
        // The pseudonym too: a change the account had under way at the first erasure may have landed after it.
        val authors = listOf(sub, pseudonym)
        votes.deleteAllOf(sub)
        if (eraseContent) comments.markDeletedOfAuthors(authors)
        comments.eraseDeletedTextOfAuthors(authors)
        comments.reassign(sub, pseudonym)
    }

    /**
     * Erases the text of the comments of deleted accounts, or only of [authorSub]'s, whose evidence period after a
     * moderator removal is over, and answers their ids. It joins the caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun eraseExpiredRemovals(authorSub: UUID?): List<UUID> {
        val ids = comments.findExpiredRemovalsOfDeletedAccounts(policy.evidenceCutoff(clock.instant()), authorSub)
        if (ids.isNotEmpty()) comments.eraseText(ids)
        return ids
    }

    /**
     * Moderator removal: 404 `comment_not_found` when absent, 409 `content_removed` when it was not `ACTIVE`. One
     * conditional UPDATE (AD-012).
     */
    @Transactional
    fun removeByModerator(id: UUID) {
        if (comments.markRemoved(id, clock.instant().truncatedTo(ChronoUnit.MICROS)) == 1) return
        if (!comments.existsById(id)) throw ApiException.commentNotFound()
        throw ApiException.contentRemoved()
    }

    @Transactional
    fun edit(
        id: UUID,
        actorSub: UUID,
        body: String,
    ): CommentResponse {
        val comment = findForUpdate(id)
        policy.requireEditable(comment.authorSub, actorSub, comment.status, comment.createdAt, clock.instant())
        val accepted = markdown.accept(body).also(policy::requireCommentBody)
        val previousBody = comment.body
        comment.body = accepted
        val editedAt = clock.instant().truncatedTo(ChronoUnit.MICROS)
        comment.editedAt = editedAt
        val repliedToSub = repliedTo(comment.postId, comment.parentId?.let(::find))
        val added = mentions.resolve(accepted, actorSub, repliedToSub, previousBody)
        val recipients = NotificationPolicy.recipientsOfCommentEdit(actorSub, repliedToSub, added)
        val response = toResponse(comment, actorSub)
        notifyAbout(comment, recipients, response.author, editedAt)
        return response
    }

    /** Tells [recipients] of [comment], in the transaction that writes it (AD-112). */
    private fun notifyAbout(
        comment: Comment,
        recipients: List<Recipient>,
        author: AuthorResponse?,
        occurredAt: Instant,
    ) {
        if (recipients.isEmpty()) return
        notifications.record(
            recipients,
            NotificationSource(
                actorSub = comment.authorSub,
                actorNickname = author?.nickname,
                type = SourceType.COMMENT,
                id = comment.getId(),
                postId = comment.postId,
                excerpt = previewOf(comment),
                replyTo = if (comment.parentId == null) ReplyTarget.POST else ReplyTarget.COMMENT,
                occurredAt = occurredAt,
            ),
        )
    }

    private fun previewOf(comment: Comment): String = markdown.preview(markdown.plainText(comment.body))

    @Transactional
    fun delete(
        id: UUID,
        actorSub: UUID,
    ) {
        val comment = findForUpdate(id)
        policy.requireAuthorOfActive(comment.authorSub, actorSub, comment.status)
        comment.status = ContentStatus.DELETED_BY_AUTHOR
    }

    /** Whom a comment answers: the author of its [parent], or of the post when it is a root. */
    private fun repliedTo(
        postId: UUID,
        parent: Comment?,
    ): UUID = parent?.authorSub ?: posts.authorOf(postId)

    private fun findForUpdate(id: UUID): Comment = comments.findForUpdate(id) ?: throw ApiException.commentNotFound()

    private fun find(id: UUID): Comment = comments.findById(id).orElseThrow { ApiException.commentNotFound() }

    /** A parent of another post is as good as absent (criterion 26). */
    private fun findInPost(
        id: UUID,
        postId: UUID,
    ): Comment = find(id).takeIf { it.postId == postId } ?: throw ApiException.commentNotFound()

    /** One batch lookup of the author (AD-008 section 3) and one of the viewer's vote. */
    private fun toResponse(
        comment: Comment,
        viewerSub: UUID,
    ): CommentResponse =
        comment.toResponse(
            authorsOf.of(setOf(comment.authorSub)),
            myVotes(viewerSub, listOf(comment))[comment.getId()] ?: 0,
            null,
        )

    /** The viewer's vote on many comments with one query; comments they did not vote on are absent. */
    private fun myVotes(
        viewerSub: UUID,
        found: Collection<Comment>,
    ): Map<UUID, Int> =
        if (found.isEmpty()) {
            emptyMap()
        } else {
            votes.findByUserAndComments(viewerSub, found.map { it.getId() }).associate { it.commentId to it.value.toInt() }
        }

    /** Placeholder rule: a comment that is not `ACTIVE` shows no body or author, but keeps its place, `score` and replies. */
    private fun Comment.toResponse(
        authors: Map<UUID, AuthorResponse>,
        myVote: Int,
        replies: List<CommentResponse>?,
    ): CommentResponse {
        val visible = policy.isVisible(status)
        return CommentResponse(
            id = getId(),
            postId = postId,
            parentId = parentId,
            depth = depth,
            body = body.takeIf { visible },
            author = authors[authorSub]?.takeIf { visible },
            score = score,
            myVote = myVote,
            status = status,
            createdAt = createdAt,
            editedAt = editedAt,
            replies = replies,
        )
    }

    private companion object {
        /** Sorts before every UUID v7, so "after START" is "from the first". */
        val START: UUID = UUID(0, 0)
    }
}

enum class CommentCursor { COMMENTS }
