package br.edu.ctforum.moderation.internal

import org.springframework.data.domain.Pageable
import org.springframework.data.domain.Slice
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface ReportCaseRepository : JpaRepository<ReportCase, UUID> {
    /**
     * The id of the target's OPEN case, created when missing. The no-op `DO UPDATE` makes `RETURNING` answer in both
     * cases and keeps the row locked until the transaction ends; a concurrent first report waits on the unique index
     * and joins the same case (criterion 36).
     */
    @Query(
        value = """
            INSERT INTO report_case (id, target_type, target_id, status, created_at)
            VALUES (uuidv7(), :type, :target, 'OPEN', now())
            ON CONFLICT (target_type, target_id) WHERE status = 'OPEN' DO UPDATE SET target_id = EXCLUDED.target_id
            RETURNING id
        """,
        nativeQuery = true,
    )
    fun openOrGet(
        @Param("type") type: String,
        @Param("target") target: UUID,
    ): UUID

    /** One report per user and target, across cases (criterion 37): 1 when inserted, 0 when the user already reported it. */
    @Modifying
    @Query(
        value = """
            INSERT INTO report (id, case_id, target_type, target_id, reporter_sub, reason, details, created_at)
            VALUES (uuidv7(), :caseId, :type, :target, :reporter, :reason, :details, now())
            ON CONFLICT (reporter_sub, target_type, target_id) DO NOTHING
        """,
        nativeQuery = true,
    )
    fun insertReportIfAbsent(
        @Param("caseId") caseId: UUID,
        @Param("type") type: String,
        @Param("target") target: UUID,
        @Param("reporter") reporter: UUID,
        @Param("reason") reason: String,
        @Param("details") details: String?,
    ): Int

    /** The reports one user made, oldest first. One statement. */
    @Query(
        value = """
            SELECT target_type AS "targetType", target_id AS "targetId", reason AS "reason", details AS "details",
                   created_at AS "createdAt"
            FROM report
            WHERE reporter_sub = :reporter
            ORDER BY created_at, id
        """,
        nativeQuery = true,
    )
    fun reportsBy(
        @Param("reporter") reporter: UUID,
    ): List<OwnReportRow>

    /** Closes an OPEN case once (AD-012): 1 when this call closed it, 0 when it was already resolved (criterion 51). */
    @Modifying
    @Query(
        value = """
            UPDATE report_case
            SET status = 'RESOLVED', resolution = :resolution, resolved_by = :actor, resolved_at = now()
            WHERE id = :id AND status = 'OPEN'
        """,
        nativeQuery = true,
    )
    fun resolve(
        @Param("id") id: UUID,
        @Param("resolution") resolution: String,
        @Param("actor") actor: UUID,
    ): Int

    /** OPEN cases, most reported first then id descending, after the keyset `(count, id)` (criterion 44). One statement. */
    @Query(
        value = """
            SELECT c.id AS "id", c.target_type AS "targetType", c.target_id AS "targetId", c.status AS "status",
                   c.resolution AS "resolution", c.resolved_at AS "resolvedAt", count(r.id) AS "reportCount",
                   min(r.created_at) AS "firstReportedAt", max(r.created_at) AS "lastReportedAt"
            FROM report_case c
            JOIN report r ON r.case_id = c.id
            WHERE c.status = 'OPEN'
            GROUP BY c.id
            HAVING count(r.id) < :count OR (count(r.id) = :count AND c.id < :id)
            ORDER BY count(r.id) DESC, c.id DESC
        """,
        nativeQuery = true,
    )
    fun pageOpen(
        @Param("count") count: Long,
        @Param("id") id: UUID,
        page: Pageable,
    ): Slice<CaseRow>

    /** RESOLVED cases, newest resolution first, after the keyset `(resolved_at, id)` (criterion 46). One statement. */
    @Query(
        value = """
            SELECT c.id AS "id", c.target_type AS "targetType", c.target_id AS "targetId", c.status AS "status",
                   c.resolution AS "resolution", c.resolved_at AS "resolvedAt", count(r.id) AS "reportCount",
                   min(r.created_at) AS "firstReportedAt", max(r.created_at) AS "lastReportedAt"
            FROM report_case c
            JOIN report r ON r.case_id = c.id
            WHERE c.status = 'RESOLVED' AND (c.resolved_at < :at OR (c.resolved_at = :at AND c.id < :id))
            GROUP BY c.id
            ORDER BY c.resolved_at DESC, c.id DESC
        """,
        nativeQuery = true,
    )
    fun pageResolved(
        @Param("at") at: Instant,
        @Param("id") id: UUID,
        page: Pageable,
    ): Slice<CaseRow>

    /** Reports per case and reason for a whole page, one statement. */
    @Query(
        value = """
            SELECT case_id AS "caseId", reason AS "reason", count(*) AS "total"
            FROM report
            WHERE case_id IN (:ids)
            GROUP BY case_id, reason
        """,
        nativeQuery = true,
    )
    fun reasonCounts(
        @Param("ids") ids: Collection<UUID>,
    ): List<ReasonCountRow>

    /** A report [sub] has on a target [pseudonym] already reported: it would break the one report per user and target. */
    @Modifying
    @Query(
        value = """
            DELETE FROM report r
            WHERE r.reporter_sub = :sub AND EXISTS (
                SELECT 1 FROM report p
                WHERE p.reporter_sub = :pseudonym AND p.target_type = r.target_type AND p.target_id = r.target_id
            )
        """,
        nativeQuery = true,
    )
    fun deleteDoubledReports(
        @Param("sub") sub: UUID,
        @Param("pseudonym") pseudonym: UUID,
    ): Int

    @Modifying
    @Query(value = "UPDATE report SET reporter_sub = :pseudonym, details = NULL WHERE reporter_sub = :sub", nativeQuery = true)
    fun reassignReports(
        @Param("sub") sub: UUID,
        @Param("pseudonym") pseudonym: UUID,
    ): Int

    @Modifying
    @Query(value = "UPDATE report_case SET resolved_by = :pseudonym WHERE resolved_by = :sub", nativeQuery = true)
    fun reassignResolutions(
        @Param("sub") sub: UUID,
        @Param("pseudonym") pseudonym: UUID,
    ): Int
}

/** A case with its report aggregates, as the queue reads it. */
interface CaseRow {
    val id: UUID
    val targetType: String
    val targetId: UUID
    val status: String
    val resolution: String?
    val resolvedAt: Instant?
    val reportCount: Long
    val firstReportedAt: Instant
    val lastReportedAt: Instant
}

/** A report as the user who made it sees it. */
interface OwnReportRow {
    val targetType: String
    val targetId: UUID
    val reason: String
    val details: String?
    val createdAt: Instant
}

interface ReasonCountRow {
    val caseId: UUID
    val reason: String
    val total: Long
}
