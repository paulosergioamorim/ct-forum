package br.edu.ctforum.profile.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant
import java.util.UUID

interface UserProfileRepository : JpaRepository<UserProfile, UUID> {
    /** [nicknames] already lowercased; served by the unique index on `lower(nickname)`, which leaves pseudonyms out. */
    @Query("SELECT p FROM UserProfile p WHERE lower(p.nickname) IN :nicknames AND p.deleted = false")
    fun findByLowerNickname(
        @Param("nicknames") nicknames: Collection<String>,
    ): List<UserProfile>

    /** Returns 0 when the sub already has a row or the nickname is taken (case-insensitive); never throws on either. */
    @Modifying
    @Query(
        value = "INSERT INTO user_profile (sub, nickname, created_at) VALUES (:sub, :nickname, now()) ON CONFLICT DO NOTHING",
        nativeQuery = true,
    )
    fun insertIfAbsent(
        @Param("sub") sub: UUID,
        @Param("nickname") nickname: String,
    ): Int

    /** Sets `banned_at` only when it is null, so concurrent bans change the row once. Returns the rows changed (0 or 1). */
    @Modifying
    @Query(value = "UPDATE user_profile SET banned_at = now() WHERE sub = :sub AND banned_at IS NULL AND NOT deleted", nativeQuery = true)
    fun ban(
        @Param("sub") sub: UUID,
    ): Int

    @Modifying
    @Query(value = "UPDATE user_profile SET banned_at = NULL WHERE sub = :sub AND banned_at IS NOT NULL", nativeQuery = true)
    fun unban(
        @Param("sub") sub: UUID,
    ): Int

    fun existsBySubAndDeletedFalse(sub: UUID): Boolean

    /** Whether a deleted account held this nickname, in any letter case. */
    @Query(
        value = """
            SELECT EXISTS (
                SELECT 1 FROM retired_nickname WHERE nickname_sha256 = sha256(convert_to(lower(:nickname), 'UTF8'))
            )
        """,
        nativeQuery = true,
    )
    fun isRetired(
        @Param("nickname") nickname: String,
    ): Boolean

    /** Keeps only the hash of the nickname [sub] holds; nothing when it has no profile. */
    @Modifying
    @Query(
        value = """
            INSERT INTO retired_nickname (nickname_sha256)
            SELECT sha256(convert_to(lower(nickname), 'UTF8')) FROM user_profile WHERE sub = :sub AND NOT deleted
            ON CONFLICT DO NOTHING
        """,
        nativeQuery = true,
    )
    fun retireNickname(
        @Param("sub") sub: UUID,
    ): Int

    @Modifying(clearAutomatically = true)
    @Query(value = "DELETE FROM user_profile WHERE sub = :sub", nativeQuery = true)
    fun deleteBySub(
        @Param("sub") sub: UUID,
    ): Int

    @Modifying
    @Query(
        value = """
            INSERT INTO user_profile (sub, nickname, created_at, deleted) VALUES (:pseudonym, :nickname, :createdAt, true)
            ON CONFLICT DO NOTHING
        """,
        nativeQuery = true,
    )
    fun insertDeletedIfAbsent(
        @Param("pseudonym") pseudonym: UUID,
        @Param("nickname") nickname: String,
        @Param("createdAt") createdAt: Instant,
    ): Int
}
