package br.edu.ctforum.support

import br.edu.ctforum.content.category.internal.CategoryServiceImpl
import br.edu.ctforum.content.comment.internal.CommentServiceImpl
import br.edu.ctforum.content.post.internal.PostServiceImpl
import br.edu.ctforum.notification.internal.NotificationService
import br.edu.ctforum.profile.internal.ProfileServiceImpl
import org.springframework.beans.factory.annotation.Autowired
import tools.jackson.databind.JsonNode
import java.util.UUID

/**
 * Like [NotificationFixture] but through the public services: the events are published by the services that own them.
 * A [TestUser] made here has no token.
 */
abstract class ServiceNotificationFixture : NotificationWaiting() {
    @Autowired
    lateinit var categoryService: CategoryServiceImpl

    @Autowired
    lateinit var postService: PostServiceImpl

    @Autowired
    lateinit var commentService: CommentServiceImpl

    @Autowired
    lateinit var profileService: ProfileServiceImpl

    @Autowired
    lateinit var notificationService: NotificationService

    private val staff = mutableSetOf<UUID>()
    protected val categoryId: String by lazy { createCategory() }

    /** A user whose profile exists, so its nickname can be mentioned. */
    protected fun user(
        nickname: String = "n${UUID.randomUUID().toString().replace("-", "").takeLast(16)}",
        role: String = "STUDENT",
    ): TestUser {
        val sub = UUID.randomUUID()
        profileService.ensureProfile(sub, nickname)
        if (role != "STUDENT") staff += sub
        return TestUser(sub, nickname, "")
    }

    protected fun createCategory(allowedCourseIds: List<UUID>? = null): String {
        val id = UUID.randomUUID().toString().replace("-", "")
        return categoryService.create("ntf$id", "ntf${id.takeLast(20)}", "", allowedCourseIds).id.toString()
    }

    protected fun publish(
        author: TestUser,
        body: String = "corpo",
        title: String = "Um título",
        category: String = categoryId,
    ): String = postService.create(UUID.fromString(category), author.sub, title, body, author.sub in staff).id.toString()

    protected fun comment(
        postId: String,
        author: TestUser,
        body: String = "resposta",
        parentId: String? = null,
    ): String =
        commentService
            .create(UUID.fromString(postId), author.sub, body, parentId?.let(UUID::fromString), author.sub in staff)
            .id
            .toString()

    /** Edits a post (`posts`) or a comment (`comments`); fields are `title` and `body`. */
    protected fun change(
        target: String,
        id: String,
        author: TestUser,
        vararg fields: Pair<String, String>,
    ) {
        val values = fields.toMap()
        if (target == "posts") {
            postService.edit(UUID.fromString(id), author.sub, values["title"], values["body"])
        } else {
            commentService.edit(UUID.fromString(id), author.sub, values.getValue("body"))
        }
    }

    protected fun delete(
        target: String,
        id: String,
        author: TestUser,
    ) {
        if (target == "posts") {
            postService.delete(UUID.fromString(id), author.sub)
        } else {
            commentService.delete(UUID.fromString(id), author.sub)
        }
    }

    /** The user's notifications once the listeners are done, as the API would write them. */
    protected fun inbox(user: TestUser): List<JsonNode> {
        settle()
        return notificationService.list(user.sub, null, 50).items.map { mapper.valueToTree<JsonNode>(it) }
    }
}
