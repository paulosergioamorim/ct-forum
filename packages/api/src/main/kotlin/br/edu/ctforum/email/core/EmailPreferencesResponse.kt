package br.edu.ctforum.email.core

data class EmailPreferencesResponse(
    val enabled: Boolean,
    val types: List<EmailTypeResponse>,
)

data class GlobalEmailPreferenceResponse(
    val enabled: Boolean,
)

data class EmailTypeResponse(
    val type: EmailType,
    val enabled: Boolean,
)
