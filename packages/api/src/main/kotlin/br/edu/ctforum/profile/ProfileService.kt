package br.edu.ctforum.profile

import java.util.UUID

/** What other modules may ask about users and do to them. */
interface ProfileService {
    /** The profiles of many users, with one query. Subs without a profile are absent from the map. */
    fun findDtos(subs: Set<UUID>): Map<UUID, UserProfileDto>

    /**
     * Who holds each of these lowercase nicknames, compared without case, with one query. Nicknames nobody holds are
     * absent from the map.
     */
    fun findSubsByNickname(nicknames: Set<String>): Map<String, UUID>

    /** Bans a user and returns whether the state changed. 404 `user_not_found` when the user has no profile. */
    fun ban(sub: UUID): Boolean

    /** Lifts a ban and returns whether the state changed. 404 `user_not_found` when the user has no profile. */
    fun unban(sub: UUID): Boolean
}
