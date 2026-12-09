package br.edu.ctforum.content.comment.internal

import br.edu.ctforum.content.AuthorResponse
import br.edu.ctforum.content.CommentEdited
import br.edu.ctforum.content.CommentExportDto
import br.edu.ctforum.content.CommentPublished
import br.edu.ctforum.content.ContentPolicy
import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.content.ContentTargetDto
import br.edu.ctforum.content.Markdown
import br.edu.ctforum.content.Mentions
import br.edu.ctforum.content.VoteExportDto
import br.edu.ctforum.content.category.CategoryService
import br.edu.ctforum.content.comment.CommentService
import br.edu.ctforum.content.post.PostService
import br.edu.ctforum.profile.ProfileService
import br.edu.ctforum.profile.UserProfileDto
import br.edu.ctforum.shared.ApiException
import br.edu.ctforum.shared.Cursor
import br.edu.ctforum.shared.DomainEvents
import org.springframework.data.domain.PageRequest
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@Service
class CommentServiceImpl(
    private val comments: CommentRepository,
    private val posts: PostService,
    private val categories: CategoryService,
    private val profiles: ProfileService,
    private val votes: CommentVoteRepository,
    private val clock: Clock,
    private val cursors: Cursor,
    private val events: DomainEvents,
    private val mentions: Mentions,
    private val markdown: Markdown,
    private val policy: ContentPolicy,
) : CommentService {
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
        events.publish(
            CommentPublished(
                commentId = saved.getId(),
                postId = postId,
                authorSub = authorSub,
                repliedToSub = repliedToSub,
                mentionedSubs = mentions.resolve(accepted, authorSub, repliedToSub),
                occurredAt = saved.createdAt,
            ),
        )
        return toResponse(saved, authorSub)
    }

    /** Roots after [cursor], oldest first, each with its whole subtree; the authors come from one batch lookup. */
    @Transactional(readOnly = true)
    fun list(
        postId: UUID,
        viewerSub: UUID,
        cursor: String?,
        limit: Int?,
    ): CommentPageResponse {
        val size = limit ?: DEFAULT_LIMIT
        if (size !in 1..MAX_LIMIT) {
            throw ApiException(HttpStatus.BAD_REQUEST, "validation_failed", "limit must be between 1 and $MAX_LIMIT.")
        }
        val after = cursor?.let { cursors.decode(it, CommentCursor.COMMENTS, values = 0).id } ?: START
        if (!posts.exists(postId)) throw ApiException(HttpStatus.NOT_FOUND, "post_not_found", "Post not found.")

        val fetched = comments.findByPostIdAndParentIdIsNullAndIdGreaterThanOrderById(postId, after, PageRequest.ofSize(size + 1))
        val roots = fetched.take(size)
        val descendants =
            if (roots.isEmpty()) emptyList() else comments.findByRootIdInAndParentIdIsNotNullOrderById(roots.map { it.getId() })
        val authors = profiles.findDtos((roots + descendants).map { it.authorSub }.toSet())
        val childrenOf = descendants.groupBy { it.parentId }
        val mine = myVotes(viewerSub, roots + descendants)

        fun build(comment: Comment): CommentResponse =
            comment.toResponse(authors, mine[comment.getId()] ?: 0, childrenOf[comment.getId()].orEmpty().map(::build))

        return CommentPageResponse(
            roots.map(::build),
            if (fetched.size >
                size
            ) {
                cursors.encode(CommentCursor.COMMENTS, roots.last().getId())
            } else {
                null
            },
        )
    }

    /** The post of a comment, for the course restriction on votes (404 `comment_not_found` when absent). */
    @Transactional(readOnly = true)
    fun postIdOf(id: UUID): UUID = find(id).postId

    @Transactional(readOnly = true)
    override fun exportOf(authorSub: UUID): List<CommentExportDto> =
        comments.findByAuthorSubOrderById(authorSub).map {
            CommentExportDto(it.getId(), it.postId, it.parentId, it.body, it.status, it.createdAt, it.editedAt)
        }

    @Transactional(readOnly = true)
    override fun votesOf(userSub: UUID): List<VoteExportDto> =
        votes.findByUserSubOrderByCreatedAtAscCommentIdAsc(userSub).map {
            VoteExportDto("COMMENT", it.commentId, it.value.toInt(), it.createdAt)
        }

    @Transactional(readOnly = true)
    override fun targets(ids: Collection<UUID>): Map<UUID, ContentTargetDto> =
        if (ids.isEmpty()) {
            emptyMap()
        } else {
            comments.findAllById(ids).associate {
                val preview = if (policy.isVisible(it.status)) markdown.preview(markdown.plainText(it.body)) else null
                it.getId() to ContentTargetDto(it.getId(), it.postId, it.authorSub, it.status, preview, it.parentId)
            }
        }

    @Transactional(propagation = Propagation.MANDATORY)
    override fun erase(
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

    @Transactional(propagation = Propagation.MANDATORY)
    override fun eraseExpiredRemovals(authorSub: UUID?): List<UUID> {
        val ids = comments.findExpiredRemovalsOfDeletedAccounts(policy.evidenceCutoff(clock.instant()), authorSub)
        if (ids.isNotEmpty()) comments.eraseText(ids)
        return ids
    }

    /** One conditional UPDATE (AD-012). */
    @Transactional
    override fun removeByModerator(id: UUID) {
        if (comments.markRemoved(id, clock.instant().truncatedTo(ChronoUnit.MICROS)) == 1) return
        if (!comments.existsById(id)) throw commentNotFound()
        throw ApiException(HttpStatus.CONFLICT, "content_removed", "This content was deleted or removed.")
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
        events.publish(
            CommentEdited(
                commentId = id,
                postId = comment.postId,
                authorSub = actorSub,
                repliedToSub = repliedToSub,
                mentionedSubs = mentions.resolve(accepted, actorSub, repliedToSub, previousBody),
                occurredAt = editedAt,
            ),
        )
        return toResponse(comment, actorSub)
    }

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

    private fun findForUpdate(id: UUID): Comment = comments.findForUpdate(id) ?: throw commentNotFound()

    private fun find(id: UUID): Comment = comments.findById(id).orElseThrow { commentNotFound() }

    /** A parent of another post is as good as absent (criterion 26). */
    private fun findInPost(
        id: UUID,
        postId: UUID,
    ): Comment = find(id).takeIf { it.postId == postId } ?: throw commentNotFound()

    private fun commentNotFound() = ApiException(HttpStatus.NOT_FOUND, "comment_not_found", "Comment not found.")

    /** One batch lookup of the author (AD-008 section 3) and one of the viewer's vote. */
    private fun toResponse(
        comment: Comment,
        viewerSub: UUID,
    ): CommentResponse =
        comment.toResponse(
            profiles.findDtos(setOf(comment.authorSub)),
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
        authors: Map<UUID, UserProfileDto>,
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
            author = authors[authorSub]?.takeIf { visible }?.let { AuthorResponse(it.sub, it.nickname) },
            score = score,
            myVote = myVote,
            status = status,
            createdAt = createdAt,
            editedAt = editedAt,
            replies = replies,
        )
    }

    private companion object {
        const val DEFAULT_LIMIT = 20
        const val MAX_LIMIT = 50

        /** Sorts before every UUID v7, so "after START" is "from the first". */
        val START: UUID = UUID(0, 0)
    }
}

/** The kind of the cursor of the roots of a post. */
enum class CommentCursor { COMMENTS, }
