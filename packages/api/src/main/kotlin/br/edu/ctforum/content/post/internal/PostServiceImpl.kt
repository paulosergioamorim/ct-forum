package br.edu.ctforum.content.post.internal

import br.edu.ctforum.content.AuthorResponse
import br.edu.ctforum.content.ContentPolicy
import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.content.ContentTargetDto
import br.edu.ctforum.content.Markdown
import br.edu.ctforum.content.Mentions
import br.edu.ctforum.content.PostEdited
import br.edu.ctforum.content.PostExportDto
import br.edu.ctforum.content.PostPublished
import br.edu.ctforum.content.VoteExportDto
import br.edu.ctforum.content.attachment.AttachmentDto
import br.edu.ctforum.content.attachment.AttachmentService
import br.edu.ctforum.content.category.CategoryService
import br.edu.ctforum.content.post.PostService
import br.edu.ctforum.profile.ProfileService
import br.edu.ctforum.profile.UserProfileDto
import br.edu.ctforum.shared.ApiException
import br.edu.ctforum.shared.Cursor
import br.edu.ctforum.shared.DomainEvents
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Pageable
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@Service
class PostServiceImpl(
    private val posts: PostRepository,
    private val categories: CategoryService,
    private val profiles: ProfileService,
    private val votes: PostVoteRepository,
    private val clock: Clock,
    private val events: DomainEvents,
    private val mentions: Mentions,
    private val markdown: Markdown,
    private val policy: ContentPolicy,
    private val attachments: AttachmentService,
    private val cursors: Cursor,
) : PostService {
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
        events.publish(PostPublished(post.getId(), authorSub, mentions.resolve(accepted, authorSub), post.createdAt))
        return toResponse(post, authorSub)
    }

    @Transactional(readOnly = true)
    override fun exportOf(authorSub: UUID): List<PostExportDto> =
        posts.findByAuthorSubOrderById(authorSub).map {
            PostExportDto(it.getId(), it.categoryId, it.title, it.body, it.status, it.createdAt, it.editedAt)
        }

    @Transactional(readOnly = true)
    override fun votesOf(userSub: UUID): List<VoteExportDto> =
        votes.findByUserSubOrderByCreatedAtAscPostIdAsc(userSub).map {
            VoteExportDto("POST", it.postId, it.value.toInt(), it.createdAt)
        }

    @Transactional(readOnly = true)
    override fun exists(id: UUID): Boolean = posts.existsById(id)

    @Transactional(readOnly = true)
    override fun categoryIdOf(id: UUID): UUID = find(id).categoryId

    @Transactional(readOnly = true)
    override fun authorOf(id: UUID): UUID = find(id).authorSub

    @Transactional(readOnly = true)
    override fun statusOf(id: UUID): ContentStatus = find(id).status

    @Transactional(readOnly = true)
    override fun targets(ids: Collection<UUID>): Map<UUID, ContentTargetDto> =
        if (ids.isEmpty()) {
            emptyMap()
        } else {
            posts.findAllById(ids).associate {
                val preview =
                    if (policy.isVisible(it.status)) "${it.title}\n${markdown.preview(markdown.plainText(it.body))}" else null
                it.getId() to ContentTargetDto(it.getId(), it.getId(), it.authorSub, it.status, preview, null)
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
        if (eraseContent) posts.markDeletedOfAuthors(authors)
        posts.eraseDeletedTextOfAuthors(authors)
        posts.reassign(sub, pseudonym)
    }

    @Transactional(propagation = Propagation.MANDATORY)
    override fun eraseExpiredRemovals(authorSub: UUID?): List<UUID> {
        val ids = posts.findExpiredRemovalsOfDeletedAccounts(policy.evidenceCutoff(clock.instant()), authorSub)
        if (ids.isNotEmpty()) posts.eraseText(ids)
        return ids
    }

    /** One conditional UPDATE (AD-012); the files stay as evidence. */
    @Transactional
    override fun removeByModerator(id: UUID) {
        if (posts.markRemoved(id, clock.instant().truncatedTo(ChronoUnit.MICROS)) == 1) {
            attachments.retain(id)
            return
        }
        if (!posts.existsById(id)) throw postNotFound()
        throw ApiException(HttpStatus.CONFLICT, "content_removed", "This content was deleted or removed.")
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
            throw ApiException(HttpStatus.BAD_REQUEST, "validation_failed", "Send a title, a body or attachmentIds.")
        }
        val accepted = body?.let(markdown::accept)
        val previousBody = post.body
        title?.let { post.title = it }
        accepted?.let { post.rewrite(it) }
        attachmentIds?.let { attachments.replace(id, actorSub, it) }
        val editedAt = clock.instant().truncatedTo(ChronoUnit.MICROS)
        post.editedAt = editedAt
        val added = accepted?.let { mentions.resolve(it, actorSub, previousBody = previousBody) }.orEmpty()
        events.publish(PostEdited(id, actorSub, added, editedAt))
        return toResponse(post, actorSub)
    }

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
        period: String,
        cursor: String?,
        limit: Int,
    ): FeedPage {
        if (limit !in 1..MAX_LIMIT) throw validation("limit must be between 1 and $MAX_LIMIT.")
        if (period !in PERIODS) throw validation("period must be one of ${PERIODS.joinToString()}.")
        categoryId?.let { categories.requireExists(it) }
        val page = PageRequest.ofSize(limit + 1)
        val found =
            when (sort) {
                FeedSort.NEW -> findNew(categoryId, cursor, page)
                FeedSort.TOP -> findTop(categoryId, period, cursor, page)
                FeedSort.HOT -> findHot(categoryId, cursor, page)
            }
        val items = found.take(limit)
        val authors = profiles.findDtos(items.map { it.authorSub }.toSet())
        val mine = myVotes(viewerSub, items)
        val ids = items.map { it.getId() }
        val commentCounts = posts.countCommentsOf(ids).associate { (post, count) -> post as UUID to (count as Long).toInt() }
        val attachmentCounts = attachments.countsOfPosts(ids)
        return FeedPage(
            items =
                items.map {
                    it.toResponse(authors, mine[it.id] ?: 0).toSummary(
                        commentCount = commentCounts[it.getId()] ?: 0,
                        attachmentCount = attachmentCounts[it.getId()] ?: 0,
                        preview = if (policy.isVisible(it.status)) markdown.preview(markdown.plainText(it.body)) else "",
                    )
                },
            nextCursor = if (found.size > limit) nextCursor(sort, items.last()) else null,
        )
    }

    private fun findNew(
        categoryId: UUID?,
        cursor: String?,
        page: Pageable,
    ): List<Post> {
        val before = cursor?.let { cursors.decode(it, FeedSort.NEW, values = 0).id }
        return when {
            categoryId == null && before == null -> posts.findByStatusOrderByIdDesc(ContentStatus.ACTIVE, page)
            categoryId == null -> posts.findByStatusAndIdLessThanOrderByIdDesc(ContentStatus.ACTIVE, requireNotNull(before), page)
            before == null -> posts.findByCategoryIdAndStatusOrderByIdDesc(categoryId, ContentStatus.ACTIVE, page)
            else -> posts.findByCategoryIdAndStatusAndIdLessThanOrderByIdDesc(categoryId, ContentStatus.ACTIVE, before, page)
        }
    }

    /** Score descending, then newest first, inside the period (criterion 21); `month` is 30 days. */
    private fun findTop(
        categoryId: UUID?,
        period: String,
        cursor: String?,
        page: Pageable,
    ): List<Post> {
        val since = PERIOD_DAYS[period]?.let { clock.instant().minus(it, ChronoUnit.DAYS) } ?: Instant.EPOCH
        val after = cursor?.let(::decodeTop)
        return when {
            categoryId == null && after == null -> posts.findTopOfAll(ContentStatus.ACTIVE, since, page)
            categoryId == null -> posts.findTopOfAllAfter(ContentStatus.ACTIVE, since, requireNotNull(after).first, after.second, page)
            after == null -> posts.findTop(categoryId, ContentStatus.ACTIVE, since, page)
            else -> posts.findTopAfter(categoryId, ContentStatus.ACTIVE, since, after.first, after.second, page)
        }
    }

    /** `hot_rank` descending, then newest first (AD-045); `period` does not apply. */
    private fun findHot(
        categoryId: UUID?,
        cursor: String?,
        page: Pageable,
    ): List<Post> {
        val after = cursor?.let { decodeRank(it, FeedSort.HOT) }
        return when {
            categoryId == null && after == null -> posts.findHotOfAll(ContentStatus.ACTIVE, page)
            categoryId == null -> posts.findHotOfAllAfter(ContentStatus.ACTIVE, requireNotNull(after).first, after.second, page)
            after == null -> posts.findHot(categoryId, ContentStatus.ACTIVE, page)
            else -> posts.findHotAfter(categoryId, ContentStatus.ACTIVE, after.first, after.second, page)
        }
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

    private fun nextCursor(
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
    ): SearchPage {
        val text = q?.trim().orEmpty()
        if (text.length !in MIN_QUERY..MAX_QUERY) throw validation("q must have $MIN_QUERY to $MAX_QUERY characters.")
        val size = limit ?: DEFAULT_LIMIT
        if (size !in 1..MAX_LIMIT) throw validation("limit must be between 1 and $MAX_LIMIT.")
        val after = cursor?.let { decodeRank(it, SearchCursor.SEARCH) }
        categoryId?.let(categories::requireExists)
        val found = posts.search(text, categoryId, after?.first ?: Double.MAX_VALUE, after?.second ?: UUID(0, 0), size + 1)
        val items = found.take(size)
        val authors = profiles.findDtos(items.map { it.authorSub }.toSet())
        return SearchPage(
            items =
                items.map {
                    SearchResult(
                        it.id,
                        it.title,
                        it.categoryId,
                        authors[it.authorSub]?.let { a ->
                            AuthorResponse(a.sub, a.nickname)
                        },
                        it.score,
                        it.createdAt,
                    )
                },
            nextCursor = if (found.size > size) cursors.encode(SearchCursor.SEARCH, items.last().rank, items.last().id) else null,
        )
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
        if (!posts.existsById(id)) throw postNotFound()
        return attachments.evidenceOfPost(id).map { it.toResponse() }
    }

    private fun validation(detail: String) = ApiException(HttpStatus.BAD_REQUEST, "validation_failed", detail)

    private fun find(id: UUID): Post = posts.findById(id).orElseThrow { postNotFound() }

    private fun findForUpdate(id: UUID): Post = posts.findForUpdate(id) ?: throw postNotFound()

    private fun postNotFound() = ApiException(HttpStatus.NOT_FOUND, "post_not_found", "Post not found.")

    /** One batch lookup of the author (AD-008 section 3), one of the viewer's vote and one of the files. */
    private fun toResponse(
        post: Post,
        viewerSub: UUID,
    ): PostResponse {
        val authors = profiles.findDtos(setOf(post.authorSub))
        val files = if (policy.isVisible(post.status)) attachments.ofPost(post.getId()) else emptyList()
        val commentCount = posts.countCommentsOf(listOf(post.getId())).sumOf { (_, count) -> (count as Long).toInt() }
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
        authors: Map<UUID, UserProfileDto>,
        myVote: Int,
        files: List<PostAttachmentResponse> = emptyList(),
        commentCount: Int = 0,
    ): PostResponse {
        val visible = policy.isVisible(status)
        return PostResponse(
            id = requireNotNull(id),
            categoryId = categoryId,
            title = title.takeIf { visible },
            body = body.takeIf { visible },
            author = authors[authorSub]?.takeIf { visible }?.let { AuthorResponse(it.sub, it.nickname) },
            score = score,
            myVote = myVote,
            status = status,
            createdAt = createdAt,
            editedAt = editedAt,
            attachments = files,
            commentCount = commentCount,
        )
    }

    private fun AttachmentDto.toResponse() = PostAttachmentResponse(id, fileName, contentType, size, url, urlExpiresAt)
}

private const val MAX_LIMIT = 50
private const val DEFAULT_LIMIT = 20
private const val MIN_QUERY = 2
private const val MAX_QUERY = 100
private val PERIODS = setOf("day", "week", "month", "all")
private val PERIOD_DAYS = mapOf("day" to 1L, "week" to 7L, "month" to 30L)

private fun PostResponse.toSummary(
    commentCount: Int,
    attachmentCount: Int,
    preview: String,
) = PostSummary(id, categoryId, title, author, score, myVote, status, createdAt, editedAt, commentCount, attachmentCount, preview)

/** The kind of the cursor of the search, whose keyset is a rank and not a [FeedSort]. */
enum class SearchCursor { SEARCH, }
