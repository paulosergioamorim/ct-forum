package br.edu.ctforum.moderation.internal

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface ModerationActionRepository : JpaRepository<ModerationAction, UUID> {
    /** The actions on the user [sub] and on the given posts and comments, oldest first. One statement. */
    @Query(
        """
        SELECT a FROM ModerationAction a
        WHERE (a.targetType = br.edu.ctforum.moderation.internal.TargetType.USER AND a.targetId = :sub)
            OR (a.targetType = br.edu.ctforum.moderation.internal.TargetType.POST AND a.targetId IN :posts)
            OR (a.targetType = br.edu.ctforum.moderation.internal.TargetType.COMMENT AND a.targetId IN :comments)
        ORDER BY a.createdAt, a.id
        """,
    )
    fun findSuffered(
        @Param("sub") sub: UUID,
        @Param("posts") postIds: Collection<UUID>,
        @Param("comments") commentIds: Collection<UUID>,
    ): List<ModerationAction>

    @Modifying
    @Query(value = "UPDATE moderation_action SET actor_sub = :pseudonym WHERE actor_sub = :sub", nativeQuery = true)
    fun reassignActor(
        @Param("sub") sub: UUID,
        @Param("pseudonym") pseudonym: UUID,
    ): Int

    /** The bans and unbans of [sub] become those of [pseudonym], without the reason written for them. */
    @Modifying(clearAutomatically = true)
    @Query(
        value = """
            UPDATE moderation_action SET target_id = :pseudonym, reason = NULL
            WHERE target_type = 'USER' AND target_id = :sub
        """,
        nativeQuery = true,
    )
    fun reassignTargetUser(
        @Param("sub") sub: UUID,
        @Param("pseudonym") pseudonym: UUID,
    ): Int

    /** Erases the reason written for the removal of these targets; the record of the removal stays. */
    @Modifying(clearAutomatically = true)
    @Query(
        value = "UPDATE moderation_action SET reason = NULL WHERE target_type = :type AND target_id IN (:ids)",
        nativeQuery = true,
    )
    fun eraseReasons(
        @Param("type") targetType: String,
        @Param("ids") targetIds: Collection<UUID>,
    ): Int
}
