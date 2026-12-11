package br.edu.ctforum.integration.profile

import br.edu.ctforum.course.internal.CourseServiceImpl
import br.edu.ctforum.profile.ProfileAccountService
import br.edu.ctforum.profile.internal.ProfileServiceImpl
import br.edu.ctforum.support.IntegrationTest
import br.edu.ctforum.support.TestJwtConfig
import br.edu.ctforum.support.assertRefused
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** `ProfileService`: creating, changing and reading profiles. */
@IntegrationTest
@Import(TestJwtConfig::class)
class ProfileServiceTest {
    @Autowired
    lateinit var profiles: ProfileServiceImpl

    @Autowired
    lateinit var courses: CourseServiceImpl

    @Autowired
    lateinit var jdbc: JdbcTemplate

    @Autowired
    lateinit var accounts: ProfileAccountService

    @Autowired
    lateinit var transactions: PlatformTransactionManager

    private fun unique(prefix: String) =
        prefix +
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(10)

    private fun count(sub: UUID) = jdbc.queryForObject("SELECT count(*) FROM user_profile WHERE sub = ?", Int::class.java, sub)

    @Test
    fun `second call returns the same nickname and does not create another row`() {
        val sub = UUID.randomUUID()
        assertEquals("repeat_user", profiles.ensureProfile(sub, "repeat.user").nickname)
        assertEquals("repeat_user", profiles.ensureProfile(sub, "repeat.user").nickname)
        assertEquals(1, count(sub))
    }

    @Test
    fun `a taken nickname gets an underscore and 4 chars of the sub, ignoring case`() {
        val second = UUID.fromString("abcd1234-0000-4000-8000-000000000000")
        assertEquals("taken_name", profiles.ensureProfile(UUID.randomUUID(), "Taken.Name").nickname)
        assertEquals("taken_name_abcd", profiles.ensureProfile(second, "taken.name").nickname)
    }

    @Test
    fun `missing preferred_username falls back to user_ plus 8 chars of the sub`() {
        val sub = UUID.fromString("deadbeef-0000-4000-8000-000000000000")
        assertEquals("user_deadbeef", profiles.ensureProfile(sub, null).nickname)
    }

    @Test
    fun `two simultaneous first calls end with exactly one row and the same nickname`() {
        val sub = UUID.randomUUID()
        val pool = Executors.newFixedThreadPool(2)
        val gate = CountDownLatch(1)
        val tasks =
            List(2) {
                Callable {
                    gate.await()
                    profiles.ensureProfile(sub, "race.user")
                }
            }
        val futures = tasks.map { pool.submit(it) }
        gate.countDown()
        val found = futures.map { it.get() }
        pool.shutdown()
        assertEquals(1, found.toSet().size)
        assertEquals(1, count(sub))
    }

    @Test
    fun `criterion 3 - another user's nickname is taken regardless of case`() {
        val name = unique("ana_")
        val first = UUID.randomUUID().also { profiles.ensureProfile(it, null) }
        val second = UUID.randomUUID().also { profiles.ensureProfile(it, null) }
        profiles.updateMe(first, name, null)
        assertRefused(409, "nickname_taken") { profiles.updateMe(second, name.uppercase(), null) }
    }

    @Test
    fun `criterion 3 - the same user may change only the case of their own nickname`() {
        val sub = UUID.randomUUID().also { profiles.ensureProfile(it, null) }
        val name = unique("ana_")
        profiles.updateMe(sub, name, null)
        assertEquals(name.uppercase(), profiles.updateMe(sub, name.uppercase(), null).nickname)
    }

    @Test
    fun `criterion 22 - an unknown course is 404 and the profile is unchanged`() {
        val id = courses.create(unique("Curso")).id
        val sub = UUID.randomUUID()
        val nickname = profiles.ensureProfile(sub, "u_${sub.toString().take(8)}").nickname
        profiles.updateMe(sub, null, id)
        assertRefused(404, "course_not_found") { profiles.updateMe(sub, null, UUID.randomUUID()) }
        assertRefused(404, "course_not_found") { profiles.updateMe(sub, unique("nick_"), UUID.randomUUID()) }
        val kept = profiles.findDtos(setOf(sub)).getValue(sub)
        assertEquals(id, kept.courseId)
        assertEquals(nickname, kept.nickname)
    }

    @Test
    fun `findDtos returns the known subs, skips the unknown and reports the ban state`() {
        val ana = UUID.randomUUID()
        val bob = UUID.randomUUID()
        profiles.ensureProfile(ana, "lookup_ana")
        profiles.ensureProfile(bob, "lookup_bob")
        jdbc.update("UPDATE user_profile SET banned_at = now() WHERE sub = ?", bob)

        val found = profiles.findDtos(setOf(ana, bob, UUID.randomUUID()))

        assertEquals(setOf(ana, bob), found.keys)
        assertEquals("lookup_ana", found.getValue(ana).nickname)
        assertFalse(found.getValue(ana).banned)
        assertTrue(found.getValue(bob).banned)
    }

    @Test
    fun `findDtos of an empty set is empty`() {
        assertEquals(emptyMap(), profiles.findDtos(emptySet()))
    }

    @Test
    fun `plan profile criterion 10 - erasing the account removes the about and the bio with the profile`() {
        val sub = UUID.randomUUID()
        profiles.ensureProfile(sub, unique("apagada_"))
        profiles.updateMe(sub, null, null, about = "sobre mim", bio = "# bio")
        assertEquals("sobre mim", accounts.export(sub)?.about)
        TransactionTemplate(transactions).executeWithoutResult { accounts.erase(sub, UUID.randomUUID()) }
        assertEquals(0, count(sub))
        assertEquals(null, accounts.export(sub))
    }
}
