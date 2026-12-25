package br.edu.ctforum.integration.architecture

import br.edu.ctforum.account.AccountErased
import br.edu.ctforum.content.CommentEdited
import br.edu.ctforum.content.CommentPublished
import br.edu.ctforum.content.PostEdited
import br.edu.ctforum.content.PostPublished
import br.edu.ctforum.moderation.CommentRemovedByModerator
import br.edu.ctforum.moderation.PostRemovedByModerator
import br.edu.ctforum.moderation.UserBanned
import br.edu.ctforum.moderation.UserUnbanned
import br.edu.ctforum.shared.events.DomainEvent
import br.edu.ctforum.support.IntegrationTest
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.modulith.events.core.EventSerializer
import java.time.Instant
import java.util.UUID
import kotlin.test.assertEquals

/**
 * Events wait in `event_publication` as a class name and JSON, possibly across a deploy. Each sample below is what was
 * stored by the version that introduced it, and today's code must still read it. A failure here means pending
 * publications would be stranded: change the event compatibly (a new field nullable or with a default, no rename).
 * Do not edit a sample to make the test pass; a new event gets a new sample.
 */
@IntegrationTest
class EventContractTest {
    @Autowired
    lateinit var serializer: EventSerializer

    private val post = UUID.fromString("01900000-0000-7000-8000-000000000001")
    private val comment = UUID.fromString("01900000-0000-7000-8000-000000000002")
    private val author = UUID.fromString("00000000-0000-4000-8000-000000000003")
    private val replied = UUID.fromString("00000000-0000-4000-8000-000000000004")
    private val mentioned =
        linkedSetOf(UUID.fromString("00000000-0000-4000-8000-000000000006"), UUID.fromString("00000000-0000-4000-8000-000000000005"))
    private val at = Instant.parse("2026-12-04T12:30:45.123456Z")

    private val postJson =
        """
        {"postId":"01900000-0000-7000-8000-000000000001","authorSub":"00000000-0000-4000-8000-000000000003",
        "mentionedSubs":["00000000-0000-4000-8000-000000000006","00000000-0000-4000-8000-000000000005"],
        "occurredAt":"2026-12-04T12:30:45.123456Z"}
        """

    private val commentJson =
        """
        {"commentId":"01900000-0000-7000-8000-000000000002","postId":"01900000-0000-7000-8000-000000000001",
        "authorSub":"00000000-0000-4000-8000-000000000003","repliedToSub":"00000000-0000-4000-8000-000000000004",
        "mentionedSubs":["00000000-0000-4000-8000-000000000006","00000000-0000-4000-8000-000000000005"],
        "occurredAt":"2026-12-04T12:30:45.123456Z"}
        """

    private val action = UUID.fromString("01900000-0000-7000-8000-000000000007")

    private val postRemovedJson =
        """
        {"actionId":"01900000-0000-7000-8000-000000000007","postId":"01900000-0000-7000-8000-000000000001",
        "authorSub":"00000000-0000-4000-8000-000000000003","occurredAt":"2026-12-04T12:30:45.123456Z"}
        """

    private val commentRemovedJson =
        """
        {"actionId":"01900000-0000-7000-8000-000000000007","commentId":"01900000-0000-7000-8000-000000000002",
        "postId":"01900000-0000-7000-8000-000000000001","authorSub":"00000000-0000-4000-8000-000000000003",
        "occurredAt":"2026-12-04T12:30:45.123456Z"}
        """

    private val userJson =
        """
        {"actionId":"01900000-0000-7000-8000-000000000007","subjectSub":"00000000-0000-4000-8000-000000000003",
        "occurredAt":"2026-12-04T12:30:45.123456Z"}
        """

    private val erasedJson = """{"erasedAt":"2026-12-04T12:30:45.123456Z"}"""

    /** Keyed by the class name as stored, written out so that renaming or moving a class fails too. */
    private val samples: Map<String, Pair<String, DomainEvent>> by lazy {
        mapOf(
            "br.edu.ctforum.account.AccountErased" to (erasedJson to AccountErased(at)),
            "br.edu.ctforum.content.PostPublished" to (postJson to PostPublished(post, author, mentioned, at)),
            "br.edu.ctforum.content.PostEdited" to (postJson to PostEdited(post, author, mentioned, at)),
            "br.edu.ctforum.content.CommentPublished" to
                (commentJson to CommentPublished(comment, post, author, replied, mentioned, at)),
            "br.edu.ctforum.content.CommentEdited" to (commentJson to CommentEdited(comment, post, author, replied, mentioned, at)),
            "br.edu.ctforum.moderation.PostRemovedByModerator" to
                (postRemovedJson to PostRemovedByModerator(action, post, author, at)),
            "br.edu.ctforum.moderation.CommentRemovedByModerator" to
                (commentRemovedJson to CommentRemovedByModerator(action, comment, post, author, at)),
            "br.edu.ctforum.moderation.UserBanned" to (userJson to UserBanned(action, author, at)),
            "br.edu.ctforum.moderation.UserUnbanned" to (userJson to UserUnbanned(action, author, at)),
        )
    }

    @Test
    fun `every stored sample is still read as the same event`() {
        for ((className, sample) in samples) {
            val (json, expected) = sample
            assertEquals(expected, serializer.deserialize(json, Class.forName(className)), className)
        }
    }

    @Test
    fun `every event has a sample`() {
        val events =
            ClassFileImporter()
                .withImportOption(ImportOption.DoNotIncludeTests())
                .importPackages("br.edu.ctforum")
                .filter { !it.isInterface && it.isAssignableTo(DomainEvent::class.java) }
                .map { it.name }
                .toSet()
        assertEquals(events, samples.keys)
    }
}
