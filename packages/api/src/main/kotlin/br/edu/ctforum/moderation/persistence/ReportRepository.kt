package br.edu.ctforum.moderation.persistence

import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.Repository
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

/** The table `report`, written and read by native SQL: there is no `Report` entity (AD-030), hence the case type. */
interface ReportRepository : Repository<ReportCase, UUID> {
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
