package br.edu.ctforum.moderation.persistence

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
