package br.edu.ctforum.profile.internal

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.util.UUID

interface UserProfileRepository : JpaRepository<UserProfile, UUID> {
    /** [nicknames] already lowercased; served by the unique index on `lower(nickname)`. */
    @Query("SELECT p FROM UserProfile p WHERE lower(p.nickname) IN :nicknames")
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
    @Query(value = "UPDATE user_profile SET banned_at = now() WHERE sub = :sub AND banned_at IS NULL", nativeQuery = true)
    fun ban(
        @Param("sub") sub: UUID,
    ): Int

    @Modifying
    @Query(value = "UPDATE user_profile SET banned_at = NULL WHERE sub = :sub AND banned_at IS NOT NULL", nativeQuery = true)
    fun unban(
        @Param("sub") sub: UUID,
    ): Int
}
