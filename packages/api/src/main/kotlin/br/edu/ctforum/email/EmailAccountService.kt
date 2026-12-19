package br.edu.ctforum.email

import java.util.UUID

/** What `email` holds of one account: what it exports of it and how it erases it. */
interface EmailAccountService {
    /** The switches of [sub]: the global one and each type it stored. A fixed number of statements. */
    fun export(sub: UUID): EmailPreferencesExportDto

    /** Deletes the global switch and every type switch of [sub], the only thing that deletes the type switches. It joins the caller's transaction. */
    fun erase(sub: UUID)
}

/** [enabled] is the global switch, `true` when none is stored; [types] holds only the types the account stored. */
data class EmailPreferencesExportDto(
    val enabled: Boolean,
    val types: List<EmailTypePreferenceExportDto>,
)

data class EmailTypePreferenceExportDto(
    val type: String,
    val enabled: Boolean,
)
