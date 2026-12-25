package br.edu.ctforum.content.post.core

import br.edu.ctforum.attachment.core.AttachmentDto
import br.edu.ctforum.attachment.core.AttachmentService
import br.edu.ctforum.content.category.core.CategoryService
import br.edu.ctforum.content.core.AuthorResponse
import br.edu.ctforum.content.core.Authors
import br.edu.ctforum.content.core.ContentPolicy
import br.edu.ctforum.content.core.ContentStatus
import br.edu.ctforum.content.core.ContentTargetDto
import br.edu.ctforum.content.core.Mentions
import br.edu.ctforum.content.core.PostExportDto
import br.edu.ctforum.content.core.VoteExportDto
import br.edu.ctforum.content.post.persistence.Post
import br.edu.ctforum.content.post.persistence.PostRepository
import br.edu.ctforum.content.post.persistence.PostVoteRepository
import br.edu.ctforum.notification.core.NotificationPolicy
import br.edu.ctforum.notification.core.NotificationService
import br.edu.ctforum.notification.core.NotificationSource
import br.edu.ctforum.notification.core.SourceType
import br.edu.ctforum.shared.error.ApiException
import br.edu.ctforum.shared.markdown.Markdown
import br.edu.ctforum.shared.paging.Cursor
import br.edu.ctforum.shared.paging.CursorPage
import br.edu.ctforum.shared.paging.limitOf
import br.edu.ctforum.shared.paging.nextCursor
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Slice
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@Service
class PostService(
    private val posts: PostRepository,
    private val categories: CategoryService,
    private val votes: PostVoteRepository,
    private val clock: Clock,
    private val notifications: NotificationService,
    private val mentions: Mentions,
    private val markdown: Markdown,
    private val policy: ContentPolicy,
    private val attachments: AttachmentService,
    private val authorsOf: Authors,
    private val cursors: Cursor,
) {
    @Transactional
    fun create(
        categoryId: UUID,
        authorSub: UUID,
        title: String,
        body: String,
        isStaff: Boolean,
        attachmentIds: List<UUID> = emptyList(),
    ): PostResponse {
        categories.requireExists(categoryId)
        categories.requireCanContribute(categoryId, authorSub, isStaff)
        val accepted = markdown.accept(body)
        // Postgres keeps microseconds; truncating keeps the response equal to what a later GET returns.
        val post =
            posts.saveAndFlush(
                Post(categoryId, authorSub, title, accepted, clock.instant().truncatedTo(ChronoUnit.MICROS)),
            )
        if (attachmentIds.isNotEmpty()) attachments.link(post.getId(), authorSub, attachmentIds)
        val response = toResponse(post, authorSub)
        notifyMentioned(mentions.resolve(accepted, authorSub), post, response.author, post.createdAt)
        return response
    }

    /** Every post [authorSub] wrote, in any state and with its text, oldest first. One statement. */
    @Transactional(readOnly = true)
    fun exportOf(authorSub: UUID): List<PostExportDto> =
        posts.findByAuthorSubOrderById(authorSub).map {
            PostExportDto(it.getId(), it.categoryId, it.title, it.body, it.status, it.createdAt, it.editedAt)
        }

    /** Every vote [userSub] has on posts, oldest first. One statement. */
    @Transactional(readOnly = true)
    fun votesOf(userSub: UUID): List<VoteExportDto> =
        votes.findByUserSubOrderByCreatedAtAscPostIdAsc(userSub).map {
            VoteExportDto("POST", it.postId, it.value.toInt(), it.createdAt)
        }

    /** Whether there is a post with this [id], in any state. */
    @Transactional(readOnly = true)
    fun exists(id: UUID): Boolean = posts.existsById(id)

    /** The category of a post, whatever its state. 404 `post_not_found` when absent. */
    @Transactional(readOnly = true)
    fun categoryIdOf(id: UUID): UUID = find(id).categoryId

    /** The author of a post, whatever its state. 404 `post_not_found` when absent. */
    @Transactional(readOnly = true)
    fun authorOf(id: UUID): UUID = find(id).authorSub

    /** The state of a post. 404 `post_not_found` when absent. */
    @Transactional(readOnly = true)
    fun statusOf(id: UUID): ContentStatus = find(id).status

    /**
     * Author, state and preview of many posts with one query; ids that do not exist are absent from the map. The preview
     * is as [ContentTargetDto] describes it.
     */
    @Transactional(readOnly = true)
    fun targets(ids: Collection<UUID>): Map<UUID, ContentTargetDto> =
        if (ids.isEmpty()) {
            emptyMap()
        } else {
            posts.findAllById(ids).associate {
                val preview = if (policy.isVisible(it.status)) previewOf(it) else null
                it.getId() to ContentTargetDto(it.getId(), it.getId(), it.authorSub, it.status, preview, null, it.title)
            }
        }

    /**
     * The account of [sub] is erased: its votes go, leaving every score; the text of the posts it had deleted is erased,
     * and with [eraseContent] its `ACTIVE` posts are deleted and erased too; all of its posts become [pseudonym]'s. The
     * text of removed posts stays here, until [eraseExpiredRemovals]. What already is [pseudonym]'s is treated the same,
     * so it is safe to run again. It joins the caller's transaction.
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
        if (eraseContent) posts.markDeletedOfAuthors(authors)
        posts.eraseDeletedTextOfAuthors(authors)
        posts.reassign(sub, pseudonym)
    }

    /**
     * Erases the text of the posts of deleted accounts, or only of [authorSub]'s, whose evidence period after a
     * moderator removal is over, and answers their ids. It joins the caller's transaction.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    fun eraseExpiredRemovals(authorSub: UUID?): List<UUID> {
        val ids = posts.findExpiredRemovalsOfDeletedAccounts(policy.evidenceCutoff(clock.instant()), authorSub)
        if (ids.isNotEmpty()) posts.eraseText(ids)
        return ids
    }

    /**
     * Moderator removal: 404 `post_not_found` when absent, 409 `content_removed` when it was not `ACTIVE`. One
     * conditional UPDATE (AD-012); the files stay as evidence.
     */
    @Transactional
    fun removeByModerator(id: UUID) {
        val removedAt = clock.instant().truncatedTo(ChronoUnit.MICROS)
        if (posts.markRemoved(id, removedAt) == 1) {
            attachments.retain(id, policy.evidenceEndsAt(removedAt))
            return
        }
        if (!posts.existsById(id)) throw ApiException.postNotFound()
        throw ApiException.contentRemoved()
    }

    @Transactional(readOnly = true)
    fun get(
        id: UUID,
        viewerSub: UUID,
    ): PostResponse = toResponse(find(id), viewerSub)

    /** At least one of [title], [body] and [attachmentIds] must be present; the last one is the whole new list. */
    @Transactional
    fun edit(
        id: UUID,
        actorSub: UUID,
        title: String?,
        body: String?,
        attachmentIds: List<UUID>? = null,
    ): PostResponse {
        val post = findForUpdate(id)
        policy.requireEditable(post.authorSub, actorSub, post.status, post.createdAt, clock.instant())
        if (title == null && body == null && attachmentIds == null) {
            throw ApiException.validation("Send a title, a body or attachmentIds.")
        }
        val accepted = body?.let(markdown::accept)
        val previousBody = post.body
        title?.let { post.title = it }
        accepted?.let { post.rewrite(it) }
        attachmentIds?.let { attachments.replace(id, actorSub, it) }
        val editedAt = clock.instant().truncatedTo(ChronoUnit.MICROS)
        post.editedAt = editedAt
        val added = accepted?.let { mentions.resolve(it, actorSub, previousBody = previousBody) }.orEmpty()
        val response = toResponse(post, actorSub)
        notifyMentioned(added, post, response.author, editedAt)
        return response
    }

    /** Tells who [post] mentions now and did not before, in the transaction that writes it (AD-112). */
    private fun notifyMentioned(
        mentionedSubs: Set<UUID>,
        post: Post,
        author: AuthorResponse?,
        occurredAt: Instant,
    ) {
        val recipients = NotificationPolicy.recipientsOfPost(post.authorSub, mentionedSubs)
        if (recipients.isEmpty()) return
        notifications.record(
            recipients,
            NotificationSource(
                actorSub = post.authorSub,
                actorNickname = author?.nickname,
                type = SourceType.POST,
                id = post.getId(),
                postId = post.getId(),
                excerpt = markdown.preview(previewOf(post)),
                replyTo = null,
                occurredAt = occurredAt,
            ),
        )
    }

    private fun previewOf(post: Post): String = "${post.title}\n${markdown.preview(markdown.plainText(post.body))}"

    /**
     * One page of a category feed (criteria 18-23). `new` pages by `id DESC` with the last id as cursor, so a post
     * created between two calls cannot shift the next page. Reads: category, posts, then one batch of authors and
     * one batch of the viewer's votes, whatever the page size.
     */
    @Transactional(readOnly = true)
    fun feed(
        categoryId: UUID?,
        viewerSub: UUID,
        sort: FeedSort,
        period: FeedPeriod,
        cursor: String?,
        limit: Int?,
    ): CursorPage<PostSummary> {
        val size = limitOf(limit)
        categoryId?.let { categories.requireExists(it) }
        val page = PageRequest.ofSize(size)
        val found =
            when (sort) {
                FeedSort.NEW -> findNew(categoryId, cursor, page)
                FeedSort.TOP -> findTop(categoryId, period, cursor, page)
                FeedSort.HOT -> findHot(categoryId, cursor, page)
            }
        val items = found.content
        val authors = authorsOf.of(items.map { it.authorSub }.toSet())
        val mine = myVotes(viewerSub, items)
        val ids = items.map { it.getId() }
        val commentCounts = posts.countCommentsOf(ids).associate { it.postId to it.total.toInt() }
        val attachmentCounts = attachments.countsOfPosts(ids)
        val summaries =
            items.map {
                it.toResponse(authors, mine[it.id] ?: 0).toSummary(
                    commentCount = commentCounts[it.getId()] ?: 0,
                    attachmentCount = attachmentCounts[it.getId()] ?: 0,
                    preview = if (policy.isVisible(it.status)) markdown.preview(markdown.plainText(it.body)) else "",
                )
            }
        return CursorPage(summaries, found.nextCursor { cursorOf(sort, it) })
    }

    private fun findNew(
        categoryId: UUID?,
        cursor: String?,
        page: Pageable,
    ): Slice<Post> {
        val before = cursor?.let { cursors.decode(it, FeedSort.NEW, values = 0).id } ?: FIRST_PAGE_ID
        if (categoryId == null) return posts.findByStatusAndIdLessThanOrderByIdDesc(ContentStatus.ACTIVE, before, page)
        return posts.findByCategoryIdAndStatusAndIdLessThanOrderByIdDesc(categoryId, ContentStatus.ACTIVE, before, page)
    }

    /** Score descending, then newest first, inside the period (criterion 21). */
    private fun findTop(
        categoryId: UUID?,
        period: FeedPeriod,
        cursor: String?,
        page: Pageable,
    ): Slice<Post> {
        val since = period.days?.let { clock.instant().minus(it, ChronoUnit.DAYS) } ?: Instant.EPOCH
        val (score, id) = cursor?.let(::decodeTop) ?: (Int.MAX_VALUE to FIRST_PAGE_ID)
        if (categoryId == null) return posts.findTopOfAllAfter(ContentStatus.ACTIVE, since, score, id, page)
        return posts.findTopAfter(categoryId, ContentStatus.ACTIVE, since, score, id, page)
    }

    /** `hot_rank` descending, then newest first (AD-045); `period` does not apply. */
    private fun findHot(
        categoryId: UUID?,
        cursor: String?,
        page: Pageable,
    ): Slice<Post> {
        val (rank, id) = cursor?.let { decodeRank(it, FeedSort.HOT) } ?: (Double.MAX_VALUE to FIRST_PAGE_ID)
        if (categoryId == null) return posts.findHotOfAllAfter(ContentStatus.ACTIVE, rank, id, page)
        return posts.findHotAfter(categoryId, ContentStatus.ACTIVE, rank, id, page)
    }

    private fun decodeTop(cursor: String): Pair<Int, UUID> {
        val (values, id) = cursors.decode(cursor, FeedSort.TOP, values = 1)
        return (values.single().toIntOrNull() ?: throw cursors.invalid()) to id
    }

    /** The keyset of `hot` and of the search: a finite rank, then the id. */
    private fun decodeRank(
        cursor: String,
        kind: Enum<*>,
    ): Pair<Double, UUID> {
        val (values, id) = cursors.decode(cursor, kind, values = 1)
        val rank = values.single().toDoubleOrNull()?.takeIf { it.isFinite() } ?: throw cursors.invalid()
        return rank to id
    }

    private fun cursorOf(
        sort: FeedSort,
        last: Post,
    ): String =
        when (sort) {
            FeedSort.NEW -> cursors.encode(FeedSort.NEW, last.getId())
            FeedSort.TOP -> cursors.encode(FeedSort.TOP, last.score, last.getId())
            FeedSort.HOT -> cursors.encode(FeedSort.HOT, last.hotRank, last.getId())
        }

    /**
     * Search (criteria 7-14): validates `q` and `limit`, one search statement, one batch of authors. The category
     * check is the only other read, and only when a filter is given.
     */
    @Transactional(readOnly = true)
    fun search(
        q: String?,
        categoryId: UUID?,
        cursor: String?,
        limit: Int?,
    ): CursorPage<SearchResult> {
        val text = q?.trim().orEmpty()
        if (text.length !in MIN_QUERY..MAX_QUERY) throw ApiException.validation("q must have $MIN_QUERY to $MAX_QUERY characters.")
        if ('\u0000' in text) throw ApiException.validation("q must not hold the character U+0000.")
        val size = limitOf(limit)
        val after = cursor?.let { decodeRank(it, SearchCursor.SEARCH) }
        categoryId?.let(categories::requireExists)
        val found = posts.search(text, categoryId, after?.first ?: Double.MAX_VALUE, after?.second ?: UUID(0, 0), PageRequest.ofSize(size))
        val items = found.content
        val authors = authorsOf.of(items.map { it.authorSub }.toSet())
        val results =
            items.map {
                SearchResult(
                    it.id,
                    it.title,
                    it.categoryId,
                    authors[it.authorSub],
                    it.score,
                    it.createdAt,
                )
            }
        return CursorPage(results, found.nextCursor { cursors.encode(SearchCursor.SEARCH, it.rank, it.id) })
    }

    @Transactional
    fun delete(
        id: UUID,
        actorSub: UUID,
    ) {
        val post = findForUpdate(id)
        policy.requireAuthorOfActive(post.authorSub, actorSub, post.status)
        post.status = ContentStatus.DELETED_BY_AUTHOR
        attachments.discardOfPost(id)
    }

    /** The files of a post in any state, for moderation: 404 `post_not_found` when there is no such post. */
    @Transactional(readOnly = true)
    fun attachmentsForModeration(id: UUID): List<PostAttachmentResponse> {
        if (!posts.existsById(id)) throw ApiException.postNotFound()
        return attachments.evidenceOfPost(id).map { it.toResponse() }
    }

    private fun find(id: UUID): Post = posts.findById(id).orElseThrow { ApiException.postNotFound() }

    private fun findForUpdate(id: UUID): Post = posts.findForUpdate(id) ?: throw ApiException.postNotFound()

    /** One batch lookup of the author (AD-008 section 3), one of the viewer's vote and one of the files. */
    private fun toResponse(
        post: Post,
        viewerSub: UUID,
    ): PostResponse {
        val authors = authorsOf.of(setOf(post.authorSub))
        val files = if (policy.isVisible(post.status)) attachments.ofPost(post.getId()) else emptyList()
        val commentCount = posts.countCommentsOf(listOf(post.getId())).sumOf { it.total.toInt() }
        return post.toResponse(authors, myVotes(viewerSub, listOf(post))[post.id] ?: 0, files.map { it.toResponse() }, commentCount)
    }

    /** The viewer's vote on many posts with one query; posts they did not vote on are absent. */
    private fun myVotes(
        viewerSub: UUID,
        posts: Collection<Post>,
    ): Map<UUID, Int> =
        if (posts.isEmpty()) {
            emptyMap()
        } else {
            votes.findByUserAndPosts(viewerSub, posts.map { it.getId() }).associate { it.postId to it.value.toInt() }
        }

    /** Placeholder rule: a post that is not `ACTIVE` shows no title, body or author (plan Surface). */
    private fun Post.toResponse(
        authors: Map<UUID, AuthorResponse>,
        myVote: Int,
        files: List<PostAttachmentResponse> = emptyList(),
        commentCount: Int = 0,
    ): PostResponse {
        val visible = policy.isVisible(status)
        return PostResponse(
            id = getId(),
            categoryId = categoryId,
            title = title.takeIf { visible },
            body = body.takeIf { visible },
            author = authors[authorSub]?.takeIf { visible },
            score = score,
            myVote = myVote,
            status = status,
            createdAt = createdAt,
            editedAt = editedAt,
            attachments = files,
            commentCount = commentCount,
        )
    }

    private fun AttachmentDto.toResponse() = PostAttachmentResponse(id, fileName, contentType, size, altText, url, urlExpiresAt)
}

/** The keyset of a first page: larger than the id of any post, as in the notifications and the report queue. */
private val FIRST_PAGE_ID = UUID(-1L, -1L)
private const val MIN_QUERY = 2
private const val MAX_QUERY = 100

private fun PostResponse.toSummary(
    commentCount: Int,
    attachmentCount: Int,
    preview: String,
) = PostSummary(id, categoryId, title, author, score, myVote, status, createdAt, editedAt, commentCount, attachmentCount, preview)

enum class SearchCursor { SEARCH }
