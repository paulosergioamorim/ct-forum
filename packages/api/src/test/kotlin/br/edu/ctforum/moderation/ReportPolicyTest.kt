package br.edu.ctforum.moderation

import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.content.internal.ContentPolicyImpl
import br.edu.ctforum.content.internal.MarkdownImpl
import br.edu.ctforum.moderation.internal.CaseStatus
import br.edu.ctforum.moderation.internal.ReportOutcome
import br.edu.ctforum.moderation.internal.ReportPolicy
import br.edu.ctforum.shared.ApiException
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Pure rules of reports: criteria 37-39. */
class ReportPolicyTest {
    private val content = ContentPolicyImpl(MarkdownImpl())

    private val author = UUID.randomUUID()
    private val reporter = UUID.randomUUID()

    @Test
    fun `criterion 34 - someone else may report active content`() {
        ReportPolicy.requireReportable(author, reporter, ContentStatus.ACTIVE, content)
    }

    @Test
    fun `criterion 38 - the author gets 403 cannot_report_own`() {
        val e = assertFailsWith<ApiException> { ReportPolicy.requireReportable(author, author, ContentStatus.ACTIVE, content) }
        assertEquals(HttpStatus.FORBIDDEN, e.status)
        assertEquals("cannot_report_own", e.code)
    }

    @Test
    fun `criterion 38 - authorship is checked before the state`() {
        val e =
            assertFailsWith<ApiException> { ReportPolicy.requireReportable(author, author, ContentStatus.REMOVED_BY_MODERATOR, content) }
        assertEquals("cannot_report_own", e.code)
    }

    @Test
    fun `criterion 39 - deleted or removed content gets 409 content_removed`() {
        for (status in listOf(ContentStatus.DELETED_BY_AUTHOR, ContentStatus.REMOVED_BY_MODERATOR)) {
            val e = assertFailsWith<ApiException> { ReportPolicy.requireReportable(author, reporter, status, content) }
            assertEquals(HttpStatus.CONFLICT, e.status)
            assertEquals("content_removed", e.code)
        }
    }

    @Test
    fun `criterion 49 and 50 - ACTIONED needs a reason of 3 to 300 characters, DISMISSED ignores it`() {
        ReportPolicy.requireValidResolution(ReportOutcome.ACTIONED, "abc")
        ReportPolicy.requireValidResolution(ReportOutcome.ACTIONED, "x".repeat(300))
        ReportPolicy.requireValidResolution(ReportOutcome.DISMISSED, null)
        ReportPolicy.requireValidResolution(ReportOutcome.DISMISSED, "x")
        for (bad in listOf(null, "", "ab", "x".repeat(301))) {
            val e = assertFailsWith<ApiException> { ReportPolicy.requireValidResolution(ReportOutcome.ACTIONED, bad) }
            assertEquals(HttpStatus.BAD_REQUEST, e.status)
            assertEquals("validation_failed", e.code)
        }
    }

    @Test
    fun `criterion 51 - only an OPEN case can be resolved`() {
        ReportPolicy.requireOpen(CaseStatus.OPEN)
        val e = assertFailsWith<ApiException> { ReportPolicy.requireOpen(CaseStatus.RESOLVED) }
        assertEquals(HttpStatus.CONFLICT, e.status)
        assertEquals("report_already_resolved", e.code)
    }

    @Test
    fun `criterion 52 - an unknown case is 404 report_not_found`() {
        val e = ReportPolicy.notFound()
        assertEquals(HttpStatus.NOT_FOUND, e.status)
        assertEquals("report_not_found", e.code)
    }

    @Test
    fun `criterion 37 - a repeated report is 409 already_reported`() {
        val e = ReportPolicy.alreadyReported()
        assertEquals(HttpStatus.CONFLICT, e.status)
        assertEquals("already_reported", e.code)
    }
}
