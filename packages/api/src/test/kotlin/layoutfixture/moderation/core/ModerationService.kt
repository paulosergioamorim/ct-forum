package layoutfixture.moderation.core

import layoutfixture.content.post.core.PostService
import layoutfixture.content.post.persistence.PostEntity
import layoutfixture.course.client.CourseClient

/** Only `core` of another slice is open. */
class ModerationService(
    val posts: PostService,
)

/** Breaks the rule of the slices. */
class UsingForeignPersistence(
    val post: PostEntity,
)

/** Breaks the rule of the slices. */
class UsingForeignClient(
    val client: CourseClient,
)
