package br.edu.ctforum

import br.edu.ctforum.content.ContentStatus
import br.edu.ctforum.moderation.ReportPolicy
import br.edu.ctforum.shared.ApiException
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Pure rules of reports: criteria 37-39. */
class ReportPolicyTest {
    private val author = UUID.randomUUID()
    private val reporter = UUID.randomUUID()

    @Test
    fun `criterion 34 - someone else may report active content`() {
        ReportPolicy.requireReportable(author, reporter, ContentStatus.ACTIVE)
    }

    @Test
    fun `criterion 38 - the author gets 403 cannot_report_own`() {
        val e = assertFailsWith<ApiException> { ReportPolicy.requireReportable(author, author, ContentStatus.ACTIVE) }
        assertEquals(HttpStatus.FORBIDDEN, e.status)
        assertEquals("cannot_report_own", e.code)
    }

    @Test
    fun `criterion 38 - authorship is checked before the state`() {
        val e = assertFailsWith<ApiException> { ReportPolicy.requireReportable(author, author, ContentStatus.REMOVED_BY_MODERATOR) }
        assertEquals("cannot_report_own", e.code)
    }

    @Test
    fun `criterion 39 - deleted or removed content gets 409 content_removed`() {
        for (status in listOf(ContentStatus.DELETED_BY_AUTHOR, ContentStatus.REMOVED_BY_MODERATOR)) {
            val e = assertFailsWith<ApiException> { ReportPolicy.requireReportable(author, reporter, status) }
            assertEquals(HttpStatus.CONFLICT, e.status)
            assertEquals("content_removed", e.code)
        }
    }

    @Test
    fun `criterion 37 - a repeated report is 409 already_reported`() {
        val e = ReportPolicy.alreadyReported()
        assertEquals(HttpStatus.CONFLICT, e.status)
        assertEquals("already_reported", e.code)
    }
}
