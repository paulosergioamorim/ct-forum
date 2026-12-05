package br.edu.ctforum.notification.internal

/** Why the recipient is told. */
enum class NotificationType { REPLY, MENTION }

/** What caused it; `sourceId` is the id of a post or of a comment accordingly. */
enum class SourceType { POST, COMMENT }
