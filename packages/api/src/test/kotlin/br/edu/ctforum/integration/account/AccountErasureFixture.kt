package br.edu.ctforum.integration.account

import br.edu.ctforum.account.core.AccountDeletionJob
import br.edu.ctforum.account.core.AccountDeletionService
import br.edu.ctforum.account.core.IdentityDeletionService
import br.edu.ctforum.support.MovableClock
import br.edu.ctforum.support.ServiceNotificationFixture
import br.edu.ctforum.support.TestUser
import org.springframework.beans.factory.annotation.Autowired
import java.time.Duration
import java.util.UUID

/** Accounts erased the way they are in the forum: asked for, left to come due, taken by the job. */
abstract class AccountErasureFixture : ServiceNotificationFixture() {
    @Autowired
    lateinit var deletions: AccountDeletionService

    @Autowired
    lateinit var job: AccountDeletionJob

    @Autowired
    lateinit var identities: IdentityDeletionService

    @Autowired
    lateinit var clock: MovableClock

    protected fun ask(
        user: TestUser,
        eraseContent: Boolean = false,
    ) {
        deletions.request(user.sub, user.nickname, eraseContent)
    }

    protected fun comeDue() = clock.advance(Duration.ofDays(7))

    /** Erases the account and answers the pseudonym that took its place. */
    protected fun erase(
        user: TestUser,
        eraseContent: Boolean = false,
    ): UUID {
        ask(user, eraseContent)
        comeDue()
        job.run()
        return pseudonymOf(user)
    }

    /** One email for [user] and one it caused, due in 2100, so the scheduled job leaves them alone. */
    protected fun storeEmailsNaming(user: TestUser) {
        val other = UUID.randomUUID()
        for ((recipient, actor) in listOf(user.sub to other, other to user.sub)) {
            jdbc.update(
                """
                INSERT INTO email_outbox (recipient_sub, actor_sub, type, subject, text_body, html_body, next_attempt_at, created_at)
                VALUES (?, ?, 'REPLY', 'assunto', 'texto', '<p>texto</p>', '2100-01-01T00:00:00Z', now())
                """,
                recipient,
                actor,
            )
        }
    }

    protected fun pseudonymOf(user: TestUser): UUID = uuid("SELECT pseudonym FROM account_deletion WHERE sub = ?", user.sub)

    protected fun isErased(user: TestUser): Boolean =
        count("SELECT count(*) FROM account_deletion WHERE sub = ? AND erased_at IS NOT NULL", user.sub) == 1

    protected fun hasProfile(user: TestUser): Boolean = count("SELECT count(*) FROM user_profile WHERE sub = ?", user.sub) == 1

    protected fun uuid(
        sql: String,
        vararg args: Any,
    ): UUID = requireNotNull(jdbc.queryForObject(sql, UUID::class.java, *args))

    protected fun text(
        sql: String,
        vararg args: Any,
    ): String? = jdbc.queryForObject(sql, String::class.java, *args)

    protected fun id(value: String): UUID = UUID.fromString(value)

    /** `table.column` of every place of the schema whose value, read as text, holds [value]. */
    protected fun placesNaming(value: UUID): Set<String> =
        jdbc
            .queryForList("SELECT table_name, column_name FROM information_schema.columns WHERE table_schema = 'public'")
            .map { it["table_name"] as String to it["column_name"] as String }
            .filter { (table, column) ->
                count("""SELECT count(*) FROM "$table" WHERE strpos(CAST("$column" AS text), ?) > 0""", value.toString()) > 0
            }.map { (table, column) -> "$table.$column" }
            .toSet()
}
