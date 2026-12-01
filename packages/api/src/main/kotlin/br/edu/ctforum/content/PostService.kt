package br.edu.ctforum.content

import br.edu.ctforum.content.internal.CategoryRepository
import br.edu.ctforum.content.internal.Post
import br.edu.ctforum.content.internal.PostRepository
import br.edu.ctforum.profile.ProfileService
import br.edu.ctforum.profile.UserProfileDto
import br.edu.ctforum.shared.ApiException
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID

@Service
class PostService(
    private val posts: PostRepository,
    private val categories: CategoryRepository,
    private val profiles: ProfileService,
) {
    @Transactional
    fun create(
        categoryId: UUID,
        authorSub: UUID,
        title: String,
        body: String,
    ): PostResponse {
        if (!categories.existsById(categoryId)) throw categoryNotFound()
        // Postgres keeps microseconds; truncating keeps the response equal to what a later GET returns.
        val post = posts.saveAndFlush(Post(categoryId, authorSub, title, body, Instant.now().truncatedTo(ChronoUnit.MICROS)))
        return toResponse(post)
    }

    @Transactional(readOnly = true)
    fun get(id: UUID): PostResponse = toResponse(find(id))

    /** At least one of [title] and [body] must be present. */
    @Transactional
    fun edit(
        id: UUID,
        actorSub: UUID,
        title: String?,
        body: String?,
    ): PostResponse {
        val post = find(id)
        ContentPolicy.requireAuthorOfActive(post.authorSub, actorSub, post.status)
        if (title == null && body == null) {
            throw ApiException(HttpStatus.BAD_REQUEST, "validation_failed", "Send a title, a body, or both.")
        }
        title?.let { post.title = it }
        body?.let { post.body = it }
        post.editedAt = Instant.now().truncatedTo(ChronoUnit.MICROS)
        return toResponse(post)
    }

    @Transactional
    fun delete(
        id: UUID,
        actorSub: UUID,
    ) {
        val post = find(id)
        ContentPolicy.requireAuthorOfActive(post.authorSub, actorSub, post.status)
        post.status = ContentStatus.DELETED_BY_AUTHOR
    }

    private fun find(id: UUID): Post =
        posts.findById(id).orElseThrow {
            ApiException(HttpStatus.NOT_FOUND, "post_not_found", "Post not found.")
        }

    /** One batch lookup of the author (AD-008 section 3); `myVote` is 0 until the votes slice. */
    private fun toResponse(post: Post): PostResponse {
        val authors = profiles.findDtos(setOf(post.authorSub))
        return post.toResponse(authors)
    }
}

/** Placeholder rule: a post that is not `ACTIVE` shows no title, body or author (plan Surface). */
fun Post.toResponse(authors: Map<UUID, UserProfileDto>): PostResponse {
    val visible = ContentPolicy.isVisible(status)
    return PostResponse(
        id = requireNotNull(id),
        categoryId = categoryId,
        title = title.takeIf { visible },
        body = body.takeIf { visible },
        author = authors[authorSub]?.takeIf { visible }?.let { AuthorResponse(it.sub, it.nickname) },
        score = score,
        myVote = 0,
        status = status,
        createdAt = createdAt,
        editedAt = editedAt,
    )
}
