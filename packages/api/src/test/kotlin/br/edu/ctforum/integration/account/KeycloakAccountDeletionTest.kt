package br.edu.ctforum.integration.account

import br.edu.ctforum.content.attachment.internal.AttachmentServiceImpl
import br.edu.ctforum.content.comment.internal.CommentVoteService
import br.edu.ctforum.content.post.internal.PostVoteService
import br.edu.ctforum.moderation.internal.ModerationService
import br.edu.ctforum.moderation.internal.ReportReason
import br.edu.ctforum.moderation.internal.ReportService
import br.edu.ctforum.support.AttachmentFixture
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.KeycloakServer
import br.edu.ctforum.support.TestClockConfig
import br.edu.ctforum.support.TestUser
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.get
import org.springframework.test.web.servlet.patch
import org.springframework.test.web.servlet.post
import tools.jackson.databind.JsonNode
import tools.jackson.databind.node.ObjectNode
import java.time.Duration
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * The identity of a deleted account against a real Keycloak with the dev realm file (plan lgpd door 5, criteria 29-32).
 * The API uses the default client and secret, so they are those of the file.
 */
@IntegrationTest
@Import(TestClockConfig::class)
class KeycloakAccountDeletionTest : AccountErasureFixture() {
    @Autowired
    lateinit var mvc: MockMvc

    @Autowired
    lateinit var postVotes: PostVoteService

    @Autowired
    lateinit var commentVotes: CommentVoteService

    @Autowired
    lateinit var attachmentService: AttachmentServiceImpl

    @Autowired
    lateinit var reports: ReportService

    @Autowired
    lateinit var moderation: ModerationService

    private val files by lazy { AttachmentFixture(attachmentService, jdbc) }

    companion object {
        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri") { KeycloakServer.issuer }
            registry.add("forum.identity.issuer-uri") { KeycloakServer.issuer }
        }
    }

    /** A person with an identity in Keycloak, able to log in. */
    private class Person(
        val username: String = "p${UUID.randomUUID().toString().replace("-", "").take(16)}",
        val email: String = "$username@uni.edu.br",
    ) {
        val sub: UUID = KeycloakServer.createUser(username, email, PASSWORD)

        fun token() = "Bearer ${KeycloakServer.accessToken(username, PASSWORD)}"

        fun login() = KeycloakServer.login(username, PASSWORD)

        fun exists() = KeycloakServer.admin("GET", "/users/$sub").statusCode() == 200

        private companion object {
            const val PASSWORD = "uma-senha-de-teste"
        }
    }

    private fun me(token: String): JsonNode =
        mapper.readTree(
            mvc
                .get("/api/v1/me") { header("Authorization", token) }
                .andExpect { status { isOk() } }
                .andReturn()
                .response.contentAsString,
        )

    private fun askOverHttp(
        token: String,
        nickname: String,
    ) = mvc
        .post("/api/v1/me/deletion") {
            header("Authorization", token)
            contentType = MediaType.APPLICATION_JSON
            content = """{"nickname":"$nickname"}"""
        }.andExpect { status { isCreated() } }

    private fun refusedAsDeleted(token: String) =
        mvc.get("/api/v1/me") { header("Authorization", token) }.andExpect {
            status { isUnauthorized() }
            jsonPath("$.code") { value("account_deleted") }
        }

    private fun requests(sub: UUID) = count("SELECT count(*) FROM account_deletion WHERE sub = ?", sub)

    private fun identityIsMarkedDeleted(sub: UUID) =
        count("SELECT count(*) FROM account_deletion WHERE sub = ? AND identity_deleted_at IS NOT NULL", sub) == 1

    /** Changes the client the API deletes users with, and puts it back. */
    private fun <T> withAccountClient(
        change: (ObjectNode) -> Unit,
        block: () -> T,
    ): T {
        val client = KeycloakServer.read("/clients?clientId=forum-account")[0] as ObjectNode
        val path = "/clients/${client["id"].asString()}"
        val changed = client.deepCopy().also(change)
        assertEquals(204, KeycloakServer.admin("PUT", path, changed.toString()).statusCode())
        try {
            return block()
        } finally {
            assertEquals(204, KeycloakServer.admin("PUT", path, client.toString()).statusCode())
        }
    }

    private fun serviceAccount(): String {
        val client = KeycloakServer.read("/clients?clientId=forum-account")[0]["id"].asString()
        return KeycloakServer.read("/clients/$client/service-account-user")["id"].asString()
    }

    @Test
    fun `door 5 - forum-account has no login flow and its service account holds only manage-users`() {
        val client = KeycloakServer.read("/clients?clientId=forum-account")[0]
        assertFalse(client["publicClient"].asBoolean())
        assertFalse(client["bearerOnly"].asBoolean())
        assertTrue(client["serviceAccountsEnabled"].asBoolean())
        listOf("standardFlowEnabled", "implicitFlowEnabled", "directAccessGrantsEnabled").forEach {
            assertFalse(client[it].asBoolean(), it)
        }

        val mappings = KeycloakServer.read("/users/${serviceAccount()}/role-mappings")
        assertTrue(mappings["realmMappings"]?.isEmpty != false, "$mappings")
        val clients = mappings["clientMappings"]
        assertEquals(listOf("realm-management"), clients.propertyNames().toList())
        assertEquals(
            listOf("manage-users"),
            clients["realm-management"]["mappings"].toList().map { it["name"].asString() },
        )

        val api = KeycloakServer.read("/clients?clientId=forum-api")[0]
        assertTrue(api["bearerOnly"].asBoolean())
        assertFalse(api["serviceAccountsEnabled"].asBoolean())
    }

    @Test
    fun `Keycloak's own account deletion stays disabled`() {
        val actions = KeycloakServer.read("/authentication/required-actions").toList()
        assertTrue(actions.none { it["alias"].asString() == "delete_account" && it["enabled"].asBoolean() }, "$actions")
    }

    @Test
    fun `criteria 29 and 32 - the identity goes with the account, and the same e-mail signs up as a new user without the ban`() {
        val ana = Person()
        val token = ana.token()
        val nickname = me(token)["nickname"].asString()
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", ana.sub)
        askOverHttp(token, nickname)

        comeDue()
        job.run()

        assertFalse(ana.exists())
        val login = ana.login()
        assertNotEquals(200, login.statusCode())
        assertEquals("invalid_grant", mapper.readTree(login.body())["error"].asString(), login.body())
        assertTrue(identityIsMarkedDeleted(ana.sub))
        refusedAsDeleted(token)

        val again = Person(ana.username, ana.email)
        assertNotEquals(ana.sub, again.sub)
        val newToken = again.token()
        val profile = me(newToken)
        assertEquals(again.sub.toString(), profile["id"].asString())
        assertFalse(profile["banned"].asBoolean())
        // The old nickname is retired, so a new one was made; and a write is not refused by a ban.
        assertNotEquals(nickname, profile["nickname"].asString())
        mvc
            .patch("/api/v1/me") {
                header("Authorization", newToken)
                contentType = MediaType.APPLICATION_JSON
                content = """{"nickname":"v${again.username.take(16)}"}"""
            }.andExpect { status { isOk() } }
        refusedAsDeleted(token)
    }

    @Test
    fun `criterion 29 - a user already absent from Keycloak counts as deleted`() {
        val ghost = user()

        erase(ghost)

        assertTrue(identityIsMarkedDeleted(ghost.sub))
    }

    @Test
    fun `criterion 30 - while Keycloak refuses the client, the request stays and the token is refused, and a later run succeeds`() {
        val ana = Person()
        val token = ana.token()
        askOverHttp(token, me(token)["nickname"].asString())
        comeDue()

        withAccountClient({ it.put("enabled", false) }) {
            job.run()
            clock.advance(Duration.ofDays(2))
            job.run()

            assertTrue(ana.exists())
            assertEquals(1, requests(ana.sub))
            assertFalse(identityIsMarkedDeleted(ana.sub))
            refusedAsDeleted(token)
        }

        job.run()

        assertFalse(ana.exists())
        assertTrue(identityIsMarkedDeleted(ana.sub))
    }

    @Test
    fun `criterion 30 - without the role to manage users the deletion is refused and tried again`() {
        val ana = Person()
        val token = ana.token()
        askOverHttp(token, me(token)["nickname"].asString())
        comeDue()
        val management = KeycloakServer.read("/clients?clientId=realm-management")[0]["id"].asString()
        val path = "/users/${serviceAccount()}/role-mappings/clients/$management"
        val role = KeycloakServer.read("/clients/$management/roles/manage-users").toString()
        assertEquals(204, KeycloakServer.admin("DELETE", path, "[$role]").statusCode())
        try {
            job.run()

            assertTrue(ana.exists())
            assertFalse(identityIsMarkedDeleted(ana.sub))
        } finally {
            assertEquals(204, KeycloakServer.admin("POST", path, "[$role]").statusCode())
        }

        job.run()

        assertFalse(ana.exists())
        assertTrue(identityIsMarkedDeleted(ana.sub))
    }

    @Test
    fun `criterion 31 - 24 hours after the identity, what was written under the old sub goes too and no table holds it`() {
        val ana = user()
        val bruno = user(role = "MODERATOR")
        val brunoPost = id(publish(bruno))
        val brunoComment = id(comment(brunoPost.toString(), bruno))
        reports.reportPost(ana.sub, brunoPost, ReportReason.SPAM, "antes da exclusão")
        val pseudonym = erase(ana, eraseContent = true)
        assertTrue(identityIsMarkedDeleted(ana.sub))
        assertEquals(setOf("account_deletion.sub"), placesNaming(ana.sub))

        // What was under way while the account was erased, and landed under the old sub afterwards.
        val straggler = TestUser(ana.sub, ana.nickname, "")
        profileService.ensureProfile(ana.sub, ana.nickname)
        val post = id(publish(straggler, title = "Atrasado", body = "texto atrasado"))
        val deletedComment = id(comment(brunoPost.toString(), straggler, "resposta atrasada"))
        delete("comments", deletedComment.toString(), straggler)
        comment(brunoPost.toString(), straggler, "outra atrasada", brunoComment.toString())
        comment(post.toString(), bruno, "resposta ao atrasado")
        postVotes.vote(brunoPost, ana.sub, 1, isStaff = false)
        commentVotes.vote(brunoComment, ana.sub, 1, isStaff = false)
        val file = files.pending(ana.sub).id
        // A report the pseudonym already holds: given to it again, it would break the one report per user and target.
        reports.reportPost(ana.sub, brunoPost, ReportReason.SPAM, "de novo")
        reports.reportComment(ana.sub, brunoComment, ReportReason.SPAM, "outra denúncia")
        moderation.ban(bruno.sub, ana.sub, "motivo do banimento atrasado")
        settle()
        val publication = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO event_publication (id, listener_id, event_type, serialized_event, publication_date, status, completion_attempts)
            VALUES (?, 'x', 'br.edu.ctforum.content.PostPublished', ?, now(), 'ABANDONED', 0)
            """,
            publication,
            """{"postId":"$post","authorSub":"${ana.sub}","mentionedSubs":[]}""",
        )
        try {
            val left = placesNaming(ana.sub)
            assertEquals(
                setOf(
                    "account_deletion.sub",
                    "attachment.owner_sub",
                    "comment.author_sub",
                    "comment_vote.user_sub",
                    "event_publication.serialized_event",
                    "moderation_action.target_id",
                    "notification.actor_sub",
                    "notification.recipient_sub",
                    "post.author_sub",
                    "post_vote.user_sub",
                    "report.reporter_sub",
                    "user_profile.sub",
                ),
                left,
            )
            val scores = { jdbc.queryForList("SELECT id, score FROM post UNION ALL SELECT id, score FROM comment ORDER BY id") }
            val scored = scores()

            clock.advance(Duration.ofHours(24).minusSeconds(1))
            job.run()

            assertEquals(left, placesNaming(ana.sub))

            clock.advance(Duration.ofSeconds(1))
            job.run()

            assertEquals(emptySet(), placesNaming(ana.sub))
            assertEquals(0, requests(ana.sub))
            assertEquals(pseudonym, uuid("SELECT author_sub FROM post WHERE id = ?", post))
            assertEquals("", text("SELECT body FROM post WHERE id = ?", post))
            assertEquals("", text("SELECT body FROM comment WHERE id = ?", deletedComment))
            assertEquals("DISCARDED", files.statusOf(file))
            assertEquals(2, count("SELECT count(*) FROM report WHERE reporter_sub = ? AND details IS NULL", pseudonym))
            assertEquals(0, count("SELECT count(*) FROM notification WHERE recipient_sub = ? OR actor_sub = ?", pseudonym, pseudonym))
            assertEquals(1, count("SELECT count(*) FROM moderation_action WHERE target_id = ? AND reason IS NULL", pseudonym))
            assertEquals(scored, scores())
            assertEquals(1, count("SELECT count(*) FROM user_profile WHERE sub = ? AND deleted", pseudonym))
            val stored = requireNotNull(text("SELECT serialized_event FROM event_publication WHERE id = ?", publication))
            assertTrue(pseudonym.toString() in stored, stored)
        } finally {
            jdbc.update("DELETE FROM event_publication WHERE id = ?", publication)
        }
    }

    @Test
    fun `criterion 31 - if the last erasure fails nothing changes and the request stays for the next run`() {
        val ana = user()
        erase(ana)
        profileService.ensureProfile(ana.sub, ana.nickname)
        jdbc.execute(
            """
            CREATE FUNCTION refuse_profile_delete() RETURNS trigger LANGUAGE plpgsql AS 'BEGIN RAISE EXCEPTION ''no''; END';
            CREATE TRIGGER refuse_profile_delete BEFORE DELETE ON user_profile
            FOR EACH ROW WHEN (OLD.sub = '${ana.sub}') EXECUTE FUNCTION refuse_profile_delete();
            """,
        )
        try {
            clock.advance(Duration.ofHours(24))
            job.run()

            assertEquals(1, requests(ana.sub))
            assertTrue(hasProfile(ana))
        } finally {
            jdbc.execute("DROP TRIGGER refuse_profile_delete ON user_profile; DROP FUNCTION refuse_profile_delete();")
        }

        job.run()

        assertEquals(0, requests(ana.sub))
        assertEquals(emptySet(), placesNaming(ana.sub))
    }
}
