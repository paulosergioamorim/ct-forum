package br.edu.ctforum.content.core

/** Life cycle of a post or comment. `DELETED_BY_AUTHOR` and `REMOVED_BY_MODERATOR` are final (plan phase-1 door 5). */
enum class ContentStatus {
    ACTIVE,
    DELETED_BY_AUTHOR,
    REMOVED_BY_MODERATOR,
}
